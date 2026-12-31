# System — Progress screen (`ui/progress/` + `ui/progress/apppicker/`)

**Last verified:** 2026-12-27 (DB v19, bloqueo-f2) · Code wins on conflict — if you find drift, fix this doc and bump the date.

> **bloqueo-f2 (2026-12-27): Progress shows nothing about blocking.** The header shield, the "Tus apps" card, the usage band and the limit controls are gone: limits and per-app usage live in the Bloqueo tab (`app-limits.md`). `ProgressFragment.onResume()` only re-arms the limit alarm. "All progress" gained two cards that came from the removed Screen time screen: 9 "Tiempo en tus apps" (`allProgressCardApps`, `StackedBarsView`, top 3 + others, sentence with the heaviest weekday) and 10 "Antes y después del límite" (`allProgressCardBeforeAfter`, `DumbbellRowView`, hidden when empty), and its phone line now counts every app. Where the text below (kept as history) mentions the usage band, `AppLimitDialog`, `AppUsageAdapter`, the shield or `navigation_screen_time`, this block wins.

The Progress tab: a fixed Day/Week/Month + range-stepper header pinned under the toolbar, then
three stacked, scrolling bands below it. A charts carousel (always renders, no permission needed,
selected via a titled `TabLayout` rather than blind swiping), then a project-progress band (also
ungated, local DB only), then a phone-usage band (gated on Usage Access) that lists tracked apps
with their daily limit and enforce toggle. The projects and usage bands are each their own card
surface so the three sections read as distinct blocks. This doc is UI/presentation only — the
usage-limit measure→warn→enforce pipeline it displays and writes to lives in `app-limits.md`, and
the `Project` entity itself lives in `projects.md`.

## Surface (manifest + entry points)
| Kind | Entry |
|---|---|
| Fragment | `ProgressFragment` — bottom-nav destination |
| Activity | `.ui.progress.apppicker.AppPickerActivity` (`exported=false`) — multi-select installed-apps picker |
| Permission (special-access) | `PACKAGE_USAGE_STATS` — see `app-limits.md` for the access-check helper |

## Files
| Class | Path | Role |
|---|---|---|
| `ProgressFragment` | `ui/progress/ProgressFragment.java` | Hosts carousel + usage band; re-checks Usage Access/Accessibility state in `onResume()` (no return callback from Settings) |
| `ProgressViewModel` | `ui/progress/ProgressViewModel.java` | Owns `TimeRange`, `ChartBundle`, usage band state, app list, project-progress rows — all DB work off `ExecutorService`, published via `postValue` |
| `TimeRange` / `Granularity` | `ui/progress/TimeRange.java`, `Granularity.java` | Immutable `(anchor day, DAY/WEEK/MONTH)`; `stepped(±1)`, `canStepForward(today)`, `label()` — single source of truth driving both bands |
| `ChartStyler` | `ui/common/chart/ChartStyler.java` | The only Java place that knows chart colours/fonts/axes (u10): hero line, comparison line, bars, stacked limit bars + `LimitLine`, usage line + FOCUS bands. API in `.claude/plans/migracion-visual-stitch-impl.md` §u10 |
| `AllProgressViewModel` / `AllProgressCards` / `PeriodBuckets` | `ui/progress/` | mejora-visual u8: «Todo tu progreso» is a NestedScrollView of 8 cards (`item_chart_card.xml`, ids `allProgressCard*`), no carousel. The VM (own `TimeRange`) posts one `AllProgressData` per period change: cards 1, 5, 6, 8 follow the period (columns from `PeriodBuckets`: day = 24 hours, week = 7 days, month = Monday weeks, year = 12 months); cards 2, 3, 4, 7 are fixed (90 days / 12 weeks / 26 weeks) and computed once. `AllProgressCards` fills the cards and sentences (`InsightPhrases`, only with data); card 8 is hidden without usage access or with < 3 measured days in the last 30 |
| `ProjectProgressRow` | `ui/progress/ProjectProgressRow.java` | Plain row data (projectId, name, colorIndex, done/total + `percent()`, minutes-in-range, `ProjectDeadlineState`) — no entity types, mirroring `AppUsageRow` |
| `ProjectProgressAdapter` | `ui/progress/ProjectProgressAdapter.java` | Renders project rows; accent colour via `ProjectListAdapter.accentColorResFor(colorIndex)` so a project looks identical here and in the Projects tab |
| `UsageDisclosureDialog` | `ui/progress/UsageDisclosureDialog.java` | Full-screen explanation and consent shown before the Usage Access Settings deep-link (base class in `ui/permissions/`, see `welcome.md`) |
| `AppPickerActivity` | `ui/progress/apppicker/AppPickerActivity.java` | Lists launchable installed apps. Two modes: pick apps for a rule (`pickIntent`, returns `EXTRA_PACKAGES`) and "always allowed" (`allowlistIntent`, saves `FocusAllowlist`) |
| `AppPickerAdapter` / `AppPickItem` | `ui/progress/apppicker/AppPickerAdapter.java`, `AppPickItem.java` | Multi-select list backing the picker |

## Flow — non-obvious hops only

1. **No return callback from Settings.** Both Usage Access and Accessibility grants are checked by re-reading system state in `ProgressFragment.onResume()` — there's no `ActivityResult` callback, so state can only change on the next resume.
2. **Dialogs share the host Fragment's ViewModel**, not a listener interface — `AppLimitDialog` does `new ViewModelProvider(requireParentFragment()).get(ProgressViewModel.class)` to call `setDailyLimit()` directly, avoiding a fragile dialog→fragment listener wire-up across configuration changes.
3. **The enforce toggle's 3 visual states are a permission projection, not a rule field**: `enforceAtLimit=false` → muted; `true` + accessibility service enabled → active (`bb_danger`); `true` + service **not yet** enabled → pending (`bb_accent_reward`, amber) — so the UI never shows "active" without the OS grant actually present.
4. **Same `TimeRange` drives all three bands** — changing the Day/Week/Month stepper re-triggers the chart query, the project-minutes query and the usage-row query from one `applyRange()` call in the ViewModel.
5. **Usage/limit writes flow into `app-limits.md`'s pipeline immediately**: `setDailyLimit`/`setEnforceAtLimit` write `AppRule` off the executor, then re-arm `UsageLimitScheduler` before refreshing the row list — a stale alarm never sees a rule that no longer matches the UI.
6. **The project band merges a live source with a range-scoped one.** `ProgressViewModel` composes a `MediatorLiveData` over `ProjectsRepository.observeAllWithCounts()` (Room `LiveData`, auto-invalidating on `project` *or* `calendarEntry` writes) and a `MutableLiveData<Map<Integer,Integer>>` of minutes-in-range posted from `applyRange()`'s executor pass. Only the merge runs on the main thread — it is pure in-memory composition, the DB reads are already off it. One `FocusEventDAO.getMinutesByProject()` call feeds *both* the band and the chart page, which is why `ProjectMinutes` carries `projectId` as well as the name.
7. **Band membership is not "active projects".** A project shows if it is `STATUS_ACTIVE` **or** has attributed minutes inside the selected range — so a project you finished last month still appears for the week you actually worked on it, without the list growing unbounded as completed projects accumulate. Sorted by minutes-in-range desc, ties by name (same ordering as the chart).

## Contracts
- Reads/Writes: `AppRule`, `ConsentRecord` (owner: `data-model.md#per-entity-readerswriters-contract-table`); `DailyStat`, `FocusEvent`, `Stats` (chart source data) · Shared with: `app-limits.md` (pipeline this screen controls), `data-model.md`

## Invariants & gotchas

- **Only the usage band is permission-locked.** The chart carousel and the project band both render from local DB rows regardless of permission state — the project band deliberately has *no* state enum (unlike `UsageBandState`), because there is no permission it could be locked on; empty simply hides its heading + list.
- **Usage is measured for all apps but only shown for tracked ones** — `AppRule.tracked` is a display filter over data that `UsageStatsRepository` already computed for every package; don't assume an untracked app has no usage data.
- **The over-limit red tint only applies in DAY view** — a week/month's accumulated usage isn't comparable to a daily limit, so `AppUsageRow.showLimitProgress` suppresses the color (but not the limit display) outside single-day granularity.
- **`fragment_progress.xml`'s root is a `LinearLayout`**, not a scroll container: a fixed header (Day/Week/Month + range stepper) sits above a `NestedScrollView` (`layout_height="0dp"` + `layout_weight="1"`) that wraps everything else. The scroll region still uses `wrap_content` lists with `nestedScrollingEnabled=false` — a naive height/weight change here tends to break the carousel or either list's scroll interaction. The project band was added **inline, not via `<include>`**, so it sidesteps `<include android:id>` shadowing a card root id ([[include-id-overrides-root-id]]) — keep it that way, or watch for that trap. `view_usage_locked.xml`'s root card has no background/elevation of its own (spec `progress-screen-visual-polish`) because it now nests inside the `usage_band` card — don't add one back without removing the outer card, or it'll double-box.
- **The Day/Week/Month selector and range stepper are now the fixed header**, pinned above the scrolling bands (spec `progress-screen-visual-polish`, 2026-09-10) — previously they sat at the bottom of the layout, below every band, which needed a scroll to reach and got worse as bands were added. Don't move them back into the scrolling `LinearLayout` without a reason; every band's data depends on this control, so it's meant to always be reachable.
- **Consent is versioned, not one-shot**: `ConsentRecord.disclosureVersion` must be bumped (in `ConsentRecord.java` constants) to re-force the disclosure dialog if either consent copy changes — an existing acceptance at an older version does not count.

## History

| Date | Change | Ref |
|---|---|---|
| 2026-06-28 | Phase 1 — charts MVP (carousel, Day/Week/Month stepper) | — |
| 2026-06-29 | Phase 2 — usage band, app picker, disclosure/consent | — |
| 2026-07-04 | Phase 3 — `AppLimitDialog`, limit/progress row rendering | — |
| 2026-07-04 | Phase 4a — enforce toggle (3-state), accessibility disclosure | — |
| 2026-07-05 | Phase 4b — Play release readiness (no screen-behavior change) | — |
| 2026-09-01 | Phase 5 — time-per-project chart page (4th, 3rd in DAY) + a third band (project progress) between the carousel and the usage band; new `FocusEventDAO.getMinutesByProject()` + `ProjectMinutes` projection feed both. Rows deep-link to project detail via `action_global_project_detail`. No schema change. | — |
| 2026-09-10 | Visual polish — Day/Week/Month + range stepper moved into a fixed header above the scrolling content; chart carousel's dot indicator replaced with a titled, fixed-mode `TabLayout` (tap-to-jump); projects/usage bands wrapped in card surfaces; "Add apps", the block-toggle chip, and the enforce-master toggle restyled as visible buttons. No schema/logic change. | — |
| 2026-10-06 | Stitch migration u10 — charts restyled through `ChartStyler` (right axis, dashed hairline grid, sage hero line with gradient + honey latest point, styled empty state). No schema/logic change. | plan `migracion-visual-stitch` |

## u17 redesign (2026-10-13, Last verified: 2026-10-13)

Since mejora-visual u7 the tiles card is a summary card (Focus + `SparkBarsView`, Sessions, Tasks) and the blocking card is "Tus apps" (7-day averages from `app_usage_daily` + live today, top 3 with `LimitBarView`, whole card -> `navigation_screen_time`); "Past 12 weeks" moved to All progress. Older description (u17): fixed header (title, shield -> `navigation_screen_time`, share = toast placeholder), `SegmentedControlView` Week/Month/Year + `PeriodNavigatorView`, a tiles card (Focus time + delta via `FocusInsightsRepository.focusMinutesComparison`, Sessions via `countFocusBetween`, Tasks done via `CalendarEntryDAO.countDoneTasksBetween`, approximate), "Past 12 weeks" line chart (current vs previous 12, `ChartStyler`), "See all your progress" -> `navigation_all_progress`, "Screen time & blocking" card (today's usage vs sum of daily limits, top 3 apps, "Manage app blocking" -> `navigation_screen_time`) and "Projects this week" rows (`ProgressRowView`, from `projectRows.minutesInRange`).
- `Granularity.YEAR` added (anchor year; `buildBundle` aggregates `daily_stat` per month for the legacy carousel). `DAY` is selectable only in All progress.
- `ProgressOverview` (flat, built in the executor, `postValue`) carries tiles + trend + `BlockingCard`; `refreshOverview` / `publishBlockingCard` run from `applyRange` / `refreshUsage`.
- u8 (mejora-visual): the carousel is gone; see `AllProgressViewModel` above. (u18: the chart carousel (`chart_pager`, `chart_dots`, `ChartCarouselAdapter`) had moved to `AllProgressFragment` (`navigation_all_progress`), with its own fragment-scoped `ProgressViewModel`, a Day/Week/Month/Year `SegmentedControlView` + `PeriodNavigatorView`, and final tab labels (Focus time / Interruptions / Time of day / Projects, `strings_all_progress.xml`). Progress keeps only the usage band at the end of the layout, summary-only: screen time + read-only `AppUsageAdapter` rows, no add-apps button, per-app toggles or enforce master (those live in Screen time); the EMPTY state CTA opens Screen time. The old projects band (`projects_band`) is replaced by the new card; `ProjectProgressAdapter` is now unused (u24 cleanup).
- Placeholders: tasks-done approximation, "23 opens blocked", NEW badge / header dot, share button.

## Consistency footer (2026-10-19, Last verified: 2026-10-19)

Plan [`racha-semanal-y-constancia`](../../plans/racha-semanal-y-constancia.md). The tiles card (Focus time / Sessions / Tasks done) is now a vertical card whose footer is **one row**: "Consistency" caption + `progressConsistencyValue` ("18/30 days", BodyStrong) + `progressConsistencyDelta` ("+3", vs the previous period at the same point if in progress; hidden when that period had no focus days) | `ConsistencyStripView` (12dp). Kept to one row on purpose — the footer adds ~50dp, not a card.
- Follows the selector like every band: Week/Month = one cell per day, Year = one cell per Monday-week (intensity = active/possible). Built in `refreshOverview` from a single `FocusEventDAO.getActiveDaysSince(previousPeriodStart)` read → `ConsistencyCalculator`; carried by `ProgressOverview.consistency`.
- Denominator = elapsed days; today counts only once it has a session (no "0/0": shown as "–" on the first day before any session).
- Tapping the row opens the streak window (`FocusStreakPopup`): since the redesign (2026-12-31) Home has no streak card.
- The rolling "last 28 days" variant (no selector) lives in `FocusStreakPopup`, for future screens without a period selector.

## mejora-visual redesign (2026-11-11, Last verified: 2026-11-11)
- **Progress** (`progressSummaryCard`): big Focus `StatTileView` with delta pill + `SparkBarsView` (per day; per month in Year), two cells (sessions with mean minutes, tasks done by `completedAtMillis`), consistency footer kept. The "Past 12 weeks" card left the screen (its `trend*` fields stay in `ProgressOverview`). `progressAppsCard` "Tus apps" replaces the blocking card: 7-day mean from `app_usage_daily` plus today live, delta against the previous 7 days only when there is a base, 3 rows with real icons.
- **All progress** is a vertical list of chart cards (no carousel) built by `AllProgressViewModel` / `AllProgressCards` / `PeriodBuckets` with the chart kit in `ui/common/chart/` (`ChartStyler` plus hand-drawn views: `SparkBarsView`, `CompareBarsView`, `HeatmapView`, `HistogramView`, `DonutView`, ...). Charts animate in with `ChartMotion` and draw statically when animations are off (`Motion.enabled`).
- **Screen time** and **App detail** (details in `app-limits.md`) read `app_usage_daily` through `UsageInsights`; the blocked-opens tiles and the NEW chip are gone (placeholders resolved).
- Large text (font_scale 1.3) was walked on every screen in u16/u17: `CompareBarsView` average label has a card-coloured halo, `ProgressRingView` shrinks its text to fit.
