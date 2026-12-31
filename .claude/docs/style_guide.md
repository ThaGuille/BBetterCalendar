# BBetterCalendar — Style Guide

**Last verified:** 2026-12-31 (rediseño, entrega 1: base e Inicio) · Code wins on conflict: if you find drift, fix this doc and bump the date.

The look is the redesign of [`rediseno-app`](../plans/rediseno-app.md): big drawings, day and night modes, amber on paper or
on night blue, Marcellus for titles and Commissioner for everything else. The base (colours, fonts, shapes, shared pieces) and
Home are done; the other screens took the new colours, fonts and corners but keep their old layout until deliveries 2 and 3.
The rules and pieces still to build are in [`estilo.md`](../plans/rediseno-app/estilo.md). What this guide calls sage, pine
or honey in older sections is the previous palette: read the token name, not the hue.

---

## 0. Layers (read this first)

| Layer | Where | Rule |
|---|---|---|
| 1. Primitives | `values/palette.xml` | Raw colours (`ink_900`, `paper_100`…). Referenced **only** from the two `colors.xml` |
| 2. Semantic tokens | `values/colors.xml` (night) and `values-notnight/colors.xml` (day): `bb_*`, `calendar_item_*` | Alias primitives; everything else references these. **Every token is in both files** (the token audit checks it) |
| 3. Type scale | `values/styles_typography.xml` | `TextAppearance.BBetter.*`; size tokens in `dimens.xml` |
| 4. Shapes & component styles | `values/styles_components.xml`, `themes.xml` | `Widget.BBetter.*`, wired from the theme |
| 5. Reusable widgets | `ui/common/widget/*View`, `ui/common/chart/ChartStyler` | Compose these on screens; see the debug gallery (§4) |
| 6. Per-screen resources | `values/strings_<area>.xml`, `values-es/strings_<area>.xml`, `values/dimens_<area>.xml`, `values/styles_<area>.xml` | One area = one file, see §3b |

When touching any UI: `bb_*` tokens + `TextAppearance.BBetter.*` + `Widget.BBetter.*`. No raw hex, no primitives outside layer 2, no literal `sp`, no `@font/` outside the typography files. The legacy palette (`azul`, `verde`, `purple_500`, `white`, `black`…) was **deleted in u24**; the token audit and the PostToolUse hook keep a blocklist so a reference to any of those names is flagged (and would not link anyway).

---

## 1. Colour palette ([`palette.xml`](../../app/src/main/res/values/palette.xml) → [`colors.xml`](../../app/src/main/res/values/colors.xml) night, [`colors.xml`](../../app/src/main/res/values-notnight/colors.xml) day)

Two layers and two modes. The full list, with the day and night value and the use of each token, is
[`colores.md`](../plans/rediseno-app/colores.md). The ones you need most:

| Token | Day | Night | Use for |
|---|---|---|---|
| `bb_surface` | `#F6F1E6` | `#0D142B` | Window background |
| `bb_surface_card` | `#FFFCF5` | `#172144` | Cards, bottom nav |
| `bb_surface_subtle` / `bb_surface_raised` | `#ECE5D6` | `#141D3D` / `#2C3866` | Fields / the chosen item inside a card |
| `bb_primary` | `#F2AC38` | `#FFC765` | **Fill** of what is pressed. Never text, tint or stroke |
| `bb_on_primary` | `#201505` | `#201505` | Text and icons on amber |
| `bb_primary_bright` | `#8A4A14` | `#FFD08A` | Links, active tab, ticked checkbox: amber as text or icon |
| `bb_accent_reward` | as `bb_primary` | as `bb_primary` | Fill of earned moments and of a switch that is on. Same limits |
| `bb_on_surface` / `bb_on_surface_muted` | `#1D2A3E` / `#58616F` | `#F5F1E7` / `#B3BDD8` | Text / secondary text |
| `bb_divider` | | | Lines between rows |
| `bb_danger` | `#B4233C` | `#FF8468` | Closed, late or delete. Nothing else is red |
| `bb_sanct_*` | | | Only what sits on the Focus drawing |
| `bb_art_sky`, `bb_on_art`, `bb_on_art_muted`, `bb_art_avatar`, `bb_on_art_avatar` | | | Only the Home drawing: its placeholder and the header over it |

`python .claude/scripts/token_audit.py` fails when a token is missing in a mode, when `bb_primary` or `bb_accent_reward` is
used as text, tint or stroke (`accent_as_text`), and on raw hex. Text pairs are computed at 4.5:1 or more and icons at 3:1.

**Modes.** `AppearancePrefs` (Automatic by default, Day, Night; the row «Aspecto» in notifications and permissions) is applied in
`DBMigration.onCreate`. Drawings go in `drawable-nodpi` (night) and `drawable-notnight-nodpi` (day) with the same name, shown
with `SceneArtView`. Code that needs the colours of a fixed mode wraps its context (`AppearancePrefs`).

### Calendar colour system (rediseno-calendario-color, 2026-11-18)

Rule: **one colour, one meaning**. The calendar does not encode the item type in colour (shape and text do), a quantity uses one hue that changes in intensity, and nothing depends on colour alone. Research and sources: [`rediseno-calendario-color.md`](../plans/rediseno-calendario-color.md).

| Token | Maps to | Use |
|---|---|---|
| `calendar_item_default` | muted text colour | Mark of tasks, events and reminders alike (cell dots, agenda bar) |
| `calendar_item_deadline` | the red of `bb_danger` | Project deadlines; always paired with the flag shape (`ic_flag_24`) or the word |
| `bb_cal_focus_1..3` | three steps from the background to amber | Focus wash of a month cell (by `CalendarHeatLevel`), only while the optional focus layer is on; `bb_cal_on_focus_3` is the number on the strongest one |
| `bb_cal_today_fill` / `bb_cal_on_today` | text colour / background | Today: day number in a filled circle |
| `bb_cal_selected_outline` | `bb_primary_bright` | Selected day: outline, the focus wash stays visible |

Do not add a colour per item type. The free colour channel is reserved for what items gain later (importance, tags). `CalendarPaletteTest` guards this: the three per-type tokens must not come back, the focus ramp grows in one direction, and the day number is WCAG AA on every wash, in both modes. Mark colours are resolved by [`ColorResolver`](../../app/src/main/java/com/example/bbettercalendar/ui/calendar/domain/ColorResolver.java).

### What not to do

- Don't reintroduce legacy names (`purple_500`, `azul`, `verde`, `white`, `black`…): they no longer exist, and the audit/hook blocklist flags them.
- Don't paint with `@android:color/white|black` or `Color.WHITE/BLACK/LTGRAY/parseColor`; use `bb_on_*` roles (`WeekViewItemAdapter` picks the one with more contrast).
- Don't introduce raw `#RRGGBB` literals or palette primitives (`amber_500`…) in layouts/Java — use a `bb_*` token (add one in both `colors.xml` aliasing a primitive if needed).
- Don't override `colorPrimary` in a new theme just to recolour one screen — use a `bg_*` drawable or a tint instead.

---

## 2. Typography ([`styles_typography.xml`](../../app/src/main/res/values/styles_typography.xml))

Two families, bundled as TTF in `res/font/` (no downloadable fonts; licences in `.stitch/assets/fonts/OFL-commissioner.txt` and `OFL-marcellus.txt`):

- **Commissioner** (400/500/600/700) for text and for **every figure**: the family **`@font/bb_font`** (400/700, the default)
  plus `@font/bb_font_medium` (500) and `@font/bb_font_semibold` (600). `Theme.BBetter` sets it, so dialogs, buttons and snackbars use it.
- **Marcellus** (400 only) for titles: `@font/bb_font_title`. Never for numbers that change: its figures have very different widths.
  It has no bold, so its styles set `textStyle="normal"`.

Changing a font = swapping the files listed in `res/font/bb_font*.xml`; nothing else names a font (the token audit counts
`@font/` / `R.font.` outside `styles_typography.xml` / `themes.xml`). Views that draw text with a `Paint` get it via
`FontHelper.appTypeface(ctx)` or `FontHelper.appTypeface(ctx, weight)`.

The single-weight families declare their face as the 400 slot and the **Bold TTF as the 700 slot**, so a `textStyle="bold"` on top
of Label/Caption/Chip gives the real 700. Counters use tabular figures (`android:fontFeatureSettings="tnum"`); for a countdown in
the middle of a sentence, `TabularDigitsSpan`.

| Style (`TextAppearance.BBetter…`) | Font | Size | Use |
|---|---|---|---|
| `.Display` / `.Stat` / `.Stat.Tile` / `.Value` | 600, `tnum` | 80 / 28 / 22 / 18 sp | Countdown and big numbers |
| `.Headline` | title | 28 sp | Screen title, the main title of Home |
| `.Greeting` | title | 26 sp, shrinks to 19 | Greeting over the Home drawing |
| `.TopBar` / `.TopBar.TwoLine` | title | 24 / 20 sp | Top bars |
| `.Title` | title | 20 sp | Section titles, dialog titles |
| `.Body` / `.BodyMuted` / `.Body.Medium` | 400 / 400 / 500 | 15 sp | Body text |
| `.BodyStrong` | 600 | 16 sp | Title of a row |
| `.Label` / `.Label.Semibold` | 400 / 600, muted | 14 sp | Second line of a row |
| `.Chip` / `.ChipLabel` | 600 | 13 / 14.5 sp | Status tag / choice chip |
| `.Button` / `.Outlined` / `.Link` / `.Small` | 700 / 600 / 600 / 600 | 18 / 16.5 / 15.5 / 15 sp | Buttons |
| `.Caption` (`.Semibold`, `.Bold`) | 500, muted | 13 sp | Meta, axis captions |
| `.Micro` (`.Bold`) | 500, muted, `tnum` | 12 sp | Weekday letters, delta chips |
| `.Default` | 400 | 14 sp | Implicit default of every TextView without a `textAppearance` (`Widget.BBetter.TextView`) |

**Colour comes from the TextAppearance.** The theme deliberately has **no** `android:textColor`:
a theme-level `android:textColor` is the last fallback of every TextView attribute and silently
overrode every TextAppearance colour (muted labels rendered white). Set `android:textColor` on a
view only when it really differs from its appearance.

**Never `android:textFontWeight` (u9 finding, fixed in u9b).** AppCompatTextHelper re-reads the
view's own attributes after the TextAppearance and resets the weight to "none" (so 500/600/700 rendered
400). Weight lives in the **family** instead (above).

**The theme's `fontFamily` overrides a TextAppearance's family — same trap as `android:textColor`.**
The theme value is the last fallback of every TextView's own attributes, so a `bb_font_medium` in
the appearance lost to the theme's `bb_font` (verified in u9b: without the fix, Caption.Semibold and
ChipLabel rendered 400). Fix: `Widget.BBetter.TextView` (the theme `android:textViewStyle`) and
`Widget.BBetter.SegmentedControl.Item` set `android:fontFamily` / `fontFamily` = **`@null`**, which stops
the lookup before the theme and reads as "no value". Any new **widget style** (Button, CheckBox,
RadioButton…) whose `android:textAppearance` uses a 500/600 appearance must do the same; 400/700
appearances don't need it (they use `bb_font`, like the theme). Appearances applied at runtime
(`setTextAppearance`, Toolbar, BottomNav, Chip) are not affected.

Always set typography via `android:textAppearance="@style/TextAppearance.BBetter.Foo"` rather than `android:fontFamily` + `android:textSize` separately, so future scale changes propagate.

---

## 3. Spacing & sizes ([`dimens.xml`](../../app/src/main/res/values/dimens.xml))

| Token | Value | Use |
|---|---|---|
| `spacing_xs / sm / card_gap / md / lg / xl` | 4 / 8 / 12 / 16 / 24 / 36 dp | 4/8 grid spacing scale (u7: `lg` was 25) |
| `radius_sm / segment / md / inner / card / button / fab / lg / sheet / pill` | 8 / 10 / 12 / 12 / 14 / 14 / 16 / 22 / 22 / 999 dp | Corner radii. Cards = `radius_card`; buttons = `radius_button`; dialogs = `radius_lg`; sheets = `radius_sheet` (top only); any pill `<shape>` = `radius_pill` |
| `elevation_card / floating / fab` | 0 / 8 / 6 dp | Tonal design: cards are flat (u7). Only the one FAB per screen keeps a shadow |
| `button_height / button_height_compact / button_text_height / button_padding_horizontal` | 56 / 52 / 48 / 24 dp | `Widget.BBetter.Button.*`; compact inside a card or a sheet |
| `play_button_size` (`home_play_button_size` aliases it) | 72 dp | Play / pause circle |
| `segmented_track_height / _padding` | 44 / 4 dp | Segmented control |
| `chip_min_height / chip_status_min_height` | 36 / 24 dp | Chips (`chip_status_min_height` is used by `Widget.BBetter.Chip.Status`) |
| `progress_linear_thickness / progress_ring_thickness` | 6 / 7 dp | Progress indicators |
| `bottom_nav_height / _item_padding_top / _bottom`, `bottom_nav_indicator_width / height` | 72 / 12 / 12, 64 / 32 dp | Bottom navigation |
| `switch_thumb_size / _off / switch_track_height` | 24 / 16 / 28 dp | Switch drawables |
| `home_margin` (`dimens_home.xml`) | 24 dp | Side margin of Home; the other screens move to it as they are redesigned |
| `icon_button_size` | 56 dp | Square icon buttons |
| `form_row_inner_height` | 45 dp | Inner height of the `BBetter.CardFormRow*` rows |
| `text_*` | see §2 | Type scale; `text_display_compact` 44sp = compact countdown (TimerPopup, FirstFocus badge) |
| `dialog_min_width` | 240 dp | Minimum popup width |

**Rule**: any new layout uses tokens. If a value is missing from the scale, add a token rather than hard-coding the dp/sp. Per-screen sizes go to `dimens_<area>.xml` (§3b), not here.

## 3b. Per-screen resources (`*_<area>.xml`)

Each migrated screen keeps **its own resource files**, so parallel work never collides in the big shared files. Decision of u24: they **stay** (do not fold them back into `strings.xml` / `dimens.xml`).

| Area | Files |
|---|---|
| `home` | `strings_home.xml`, `dimens_home.xml` |
| `focus` | `strings_focus.xml` (+ `values-es`), `dimens_focus.xml` |
| `cycle` | `strings_cycle.xml`, `dimens_cycle.xml`, `styles_cycle.xml` |
| `projects` | `strings_projects.xml`, `dimens_projects.xml` |
| `progress` | `strings_progress.xml`, `dimens_progress.xml` |
| `all_progress` | `strings_all_progress.xml` |
| `blocking` | `strings_blocking.xml`, `dimens_blocking.xml`, `styles_blocking.xml` |
| `app_detail` | `strings_app_detail.xml`, `dimens_app_detail.xml`, `styles_app_detail.xml` |
| `calendar` | `dimens_calendar.xml` |
| `splash` | `dimens_splash.xml` |

Rules: new strings in `values/strings_<area>.xml` **and** `values-es/strings_<area>.xml`; dimens in `dimens_<area>.xml`; no new colour primitives (an unavoidable colour goes to `colors_<area>.xml` as an alias of a primitive and is explained in the unit notes). Shared widgets and the original Home/popups resources still live in `strings.xml` / `dimens.xml`. Unused resources: run `./gradlew lint` and review `UnusedResources` (u24 cleaned the backlog).

---

## 4. Reusable component styles

### Shapes & components — [`styles_components.xml`](../../app/src/main/res/values/styles_components.xml) (u7)

Default styles are wired from `Theme.BBetter` **and** `Base.Theme.BBetter.Dialog` (keep both
blocks identical — a MaterialComponents dialog parent would otherwise reset them), so a plain
`<Button>` / `MaterialCardView` / `Chip` / `SwitchMaterial` / `FloatingActionButton` /
`BottomNavigationView` / progress indicator already looks right without `style=""`.

| Style | Theme attr | What |
|---|---|---|
| `ShapeAppearance.BBetter.Card / .Button / .Fab / .Sheet / .Pill` | `shapeAppearanceMedium/Small/LargeComponent` | 14 · 14 · 16 · 22 (top only) · 50 % |
| `Widget.BBetter.Card` | `materialCardViewStyle` | `MaterialCardView`: surface_card, 14dp, hairline `bb_divider`, no elevation, 16dp padding |
| `Widget.BBetter.Button` (= `.Primary`) / `.Compact` | `materialButtonStyle` | The one filled button of a screen: amber, dark text, 56dp / 52dp in a sheet or a card |
| `Widget.BBetter.Button.Secondary` / `.Small` | `materialButtonOutlinedStyle` | Outlined 1.5dp, 52dp / 44dp in a row |
| `Widget.BBetter.Button.Reward` | — | Filled, for a celebration |
| `Widget.BBetter.Button.Text` / `.Quiet` / `.Danger` | — | Text only: link (`bb_primary_bright`) / muted, for what matters less («Cambiar el tiempo», «Quitar») / red; 48dp |
| `Widget.BBetter.CheckBox` | — | 22dp box with a 7dp corner in a 48dp touch area; `checkbox_overhang` aligns it with the margin |
| `Widget.BBetter.DialogTitle` / `.DialogBody` | `ThemeOverlay.BBetter.MaterialAlertDialog` | Text of `MaterialAlertDialogBuilder`: the stock styles bring Roboto |
| `Widget.BBetter.FAB` | `floatingActionButtonStyle` | Amber, 16dp corner. The shape is an overlay (`shapeAppearanceOverlay`): the Material parent sets a 50 % one that wins over `shapeAppearance` |
| `Widget.BBetter.SegmentedControl` + `.Item` | — | Pill track + pill items; selection via `setSelected` (or `checked` on a RadioButton). Text/background are selectors (`bb_segmented_item_text`, `bg_segmented_item`). Not `MaterialButtonToggleGroup`: MDC 1.9.0 squares the inner corners and throws on custom backgrounds |
| `Widget.BBetter.Chip` / `.Chip.Status` | `chipStyle` | Choice chip (outline → sage when checked) / uppercase status tag on `bb_primary_container` |
| `Widget.BBetter.Switch` | `switchStyle` | `SwitchMaterial` with MD3-like drawables `bb_switch_track` / `bb_switch_thumb`. Don't set `thumbTint` / `trackTint` in layouts |
| `Widget.BBetter.LinearProgress` / `.CircularProgress` | `linear/circularProgressIndicatorStyle` | 6dp sage bar on raised track / 7dp ring on surface_card |
| `Widget.BBetter.BottomNav` (+ `.ActiveIndicator`) | `bottomNavigationStyle` | Pine Card bar, labels on, sage active icon over a Forest pill |
| `Widget.BBetter.Toolbar` | `toolbarStyle` | surface background, Headline title |
| `Widget.BBetter.BottomSheet` | `bottomSheetStyle` (in `ThemeOverlay.BBetter.BottomSheetDialog`) | surface_card, 24dp top corners. The sheet layout's root must not set a background |
| `Widget.BBetter.Snackbar` (+ `SnackbarText`, `SnackbarButton`) | `snackbarStyle`, `snackbarTextViewStyle`, `snackbarButtonStyle` | surface_highest, 12dp corners, Body text, bright sage action |
| `bg_popup_menu` | `popupMenuBackground` (+ `textAppearanceLarge/SmallPopupMenu` = Body) | surface_highest, 12dp corners. Anchor the menu of a button at the right edge with `Gravity.END` |

Button / chip label appearances: `TextAppearance.BBetter.Button` (theme `textAppearanceButton`,
15sp 700 sentence case) and `TextAppearance.BBetter.ChipLabel` (12sp 600 sentence case).

### Reusable widgets — `ui/common/widget/` (u9)

Compound views with their own `view_*.xml` and `declare-styleable` attrs
([`attrs_widgets.xml`](../../app/src/main/res/values/attrs_widgets.xml), every attr prefixed per widget).
Screens (u13–u20) compose these instead of re-building the panel. All states are visible in the
debug-only `DebugGalleryActivity` (`app/src/debug/`):
`adb shell am start -n io.github.thaguille.bbettercalendar/com.example.bbettercalendar.debug.DebugGalleryActivity`.
The one-line Java API of each view is in `.claude/plans/migracion-visual-stitch-impl.md` § u9.

| View | Panel |
|---|---|
| `StatTileView` | label · number (+unit) · [bar] · [delta chip] · [sub]; own card or bare (`tileCard`) |
| `SectionHeaderView` | [icon] title [NEW badge] / subtitle · meta (text or pill) / text action |
| `StreakWeekView` | Weekly streak: 7 day dots from `StreakCalculator.Result` (done honey · rest quiet disc · today ring · future hairline) + flame "N weeks" and "3/4 days" (top) or honey pill (end) |
| `ConsistencyStripView` | One 12dp row of rounded day/week cells from `ConsistencyCalculator.Cell`s (honey, alpha = active/possible) — no text; the screen sets the summary + content description |
| `ProgressRowView` | title · value / 6dp bar (colour per project) |
| `LimitLineView` | rule on the left · state on the right · bar below; normal and big sizes, muted when the rule is off (Bloqueo) |
| `PeriodNavigatorView` | "This week · Mon – Sun" · ‹ › |
| `SegmentedControlView` | Pill segmented control (wraps `Widget.BBetter.SegmentedControl(.Item)`) |
| `AvatarView` | Canvas-drawn initials avatar: none / studying (sage ring) / away (40 %), dot, badge |
| `StepperView` | − value unit / caption + on a dark track, min/max/step; `app:stepperSmall` = 28dp buttons with a 48dp touch target, values given by the caller |
| `SceneArtView` | A drawing across the screen (`app:sceneArt`), decoded off the main thread at the width of the view and melted into `bb_surface` at the bottom (`sceneMeltStart`, `sceneMeltEnd`); `bb_art_sky` until it is ready. Decorative: ignored by TalkBack |
| `RowDividers` | `ItemDecoration`: a hairline between rows of a list without cards |
| `EmptyStateView` | icon disc · title · message · [secondary action] |

#### Projects widgets (rediseno-proyectos u3, 2026-11-25)

| View | Panel |
|---|---|
| `TaskCheckView` (`ui/common/widget/`) | Square task checkbox: 17dp box (14dp with `app:checkSmall`) in a 48dp touch area. Priority is only the border colour (high `bb_danger`, medium `bb_secondary`, low / none `bb_checkbox_border`); checked = `bb_primary` fill with the sprout (`ic_sprout_check`). API `setPriority`, `setTaskTitle`, `setChecked` (silent, for binding rows), `toggle` (touch: animates + notifies), `setOnCheckedChangeListener`. The pop uses `Motion` and does nothing with animations off |
| `FocusTimerButton` | Stopwatch (`ic_timer_24`) in a translucent amber disc (`bb_sanct_primary`) with an amber ring of attributed minutes (shared `RingPainter`); `setGoal(attributed, goal)`, `setProgress`, `setRunning` (pause icon), `app:timerPlayIcon` / `setPlayIcon` (play instead of the stopwatch: Home, and rows whose check already is the stopwatch); `app:timerSize` = `row` 34dp / `big` 42dp, always a 48dp touch area |
| Amber on a task row | Amber means "this is Focus": the Projects button, "Pomodoro only" and the stopwatch instead of the check. On Home the row in progress says «En marcha» in `bb_primary_bright` |
| `ProjectBubbleView` | 56dp view, 42dp circle in the project colour with its icon, progress ring (hand-drawn, any project colour), `setBadge(count, late)` ("9+" from 10), `setSelected`, `setNewProject` (dashed). Used by the Projects selector |
| `ProjectAccents` | Pure helper: `colorResFor(int)` (cycles `bb_project_1..4`, negative-safe), `projectIconRes(key)`, `tagIconRes(key)`, `tagColorRes(key)` and the key lists. Progress takes its project colour from here |
| `WrapRowLayout` | Row of facts that goes on to the next line when it does not fit (`app:wrapGapH`, `wrapGapV`); `GONE` children leave no hole. The task row and the project summary |
| `OptionGridLayout` | Options in columns of the same width; drops columns when a text does not fit (large font) or one option would be alone in the last row (`app:optionColumns`, `optionMinColumns`, `optionGap`). Use it instead of a `ChipGroup` for a picker: free-width chips left ragged rows |

Colour: **`bb_project_2` is plum** (`plum_400` by night, `plum_700` by day; D-P13) so projects never read as Focus amber or `bb_danger`; contrast checked by `.claude/scripts/check_project_colours.py` (prints `project colours ok`). A project's lit card = `bg_card_lit` + a view with the tintable `bg_glow_project` (`backgroundTint` = project colour); there is no per-colour drawable. Everything amber on the Projects screen means "focus". Debug gallery: `DebugProjectsGalleryActivity` (widgets) and `DebugPickersGalleryActivity` (pickers), both in `app/src/debug/`.

### Charts — `ui/common/chart/` (u10, u13b)

`ChartStyler` (instance per context) styles every MPAndroidChart: `styleChart`, `styleUsageLine`, `focusBandsData`, `styleLimitBars` / `splitAtLimit` / `addLimitLine` and the legend/axis helpers; fonts via `FontHelper`. Bars and FOCUS bands are rounded by `RoundedBarChartRenderer`, `RoundedCombinedChartRenderer` and `BandBarDataSet`, hooked from `ChartStyler.styleChart` (idempotent) — never call `chart.setRenderer` yourself. The API is only ever extended, not renamed.

### Debug gallery

`DebugGalleryActivity` (`app/src/debug/`, debug builds only) shows every widget state and chart variant: `adb shell am start -n io.github.thaguille.bbettercalendar/com.example.bbettercalendar.debug.DebugGalleryActivity`. Captures `mig-u13b-gallery-chips.png` and `mig-u13b-gallery-bars.png`. Debug builds also have the secondary-destination jump (`bb_debug_nav`, see `bbetter-selectors.md`).

### Per-screen styles

| Style | File | Purpose |
|---|---|---|
| `TextAppearance.BBetter.CycleTitle` / `.CycleTileValue` | `styles_cycle.xml` | Cycle complete title / tile values |
| `Widget.BBetter.Chip.Preset` | `styles_app_detail.xml` | Limit presets (30m / 45m / 1h / no limit) |
| `TextAppearance.BBetter.Body.Medium` | `styles_typography.xml` | 500 body (task titles, u13b) |

### From [`style.xml`](../../app/src/main/res/values/style.xml) (what is left after u24)

| Style | Purpose |
|---|---|
| `BBetter.CardFormRow` / `.Title` / `.Value` | Card form rows of the create event / task screens |
| `BBetter.WeekdayToggle` | Round weekday toggle of the repetition popup |
| `CalendarLegendDay` | Calendar legend header (the one literal `12sp` left in the audit baseline) |
| `Base.Theme.BBetter.Dialog` | DayNight dialog theme carrying the `bb_*` colour roles — parent of the two below; keep its block in sync with `Theme.BBetter` |
| `RoundedDialog` | 90% width dialog on `rounded_square` (`bb_surface_card`, radius 24) — pass to `AlertDialog.Builder(ctx, R.style.RoundedDialog)` |
| `RewardDialog` | Transparent floating window for the reward card (`FirstFocusCelebrationPopup`) |

The 17 dead styles of the pre-migration era (`FormRow*`, `ToggleRow*`, `TimerRow*`, `Stepper*`, `DialogText`, `IconButtonSquare`, `fab_3_rounded`…) were deleted in u24.

When adding a new visual primitive, look here and in `styles_components.xml` first — there is usually a style to extend.

---

## 4b. Movimiento y profundidad (mejora-visual u2)

Base de movimiento y de profundidad. Los tiempos son enteros en [`motion.xml`](../../app/src/main/res/values/motion.xml); las curvas, interpoladores en `res/interpolator/`. Java los lee con `ui/common/motion/Motion` (`Motion.duration(ctx, R.integer.x)` devuelve 0 con las animaciones del sistema desactivadas: entonces nada se mueve y todo queda en su estado final).

### Tiempos

| Entero | ms | Uso |
|---|---|---|
| `bb_motion_press_down` | 80 | Pulsar: escala a 0,93 |
| `bb_motion_press_up` | 300 | Soltar: vuelta con rebote |
| `bb_motion_toggle` | 200 | Casillas, interruptores, chips |
| `bb_motion_expand` | 250 | Expandir / plegar |
| `bb_motion_screen_enter` | 300 | Entrada de pantalla |
| `bb_motion_screen_exit` | 250 | Salida de pantalla |
| `bb_motion_chart` | 450 | Entrada de un grafico |
| `bb_motion_chart_stagger` | 40 | Retraso entre barras / puntos |
| `bb_motion_count_up` | 600 | Cifras que cuentan hasta su valor |
| `bb_motion_celebrate` | 900 | Celebracion |

### Curvas

| Interpolador | cubic-bezier | Uso |
|---|---|---|
| `bb_standard` | 0.2, 0, 0, 1 | Movimiento general |
| `bb_decelerate` | 0.05, 0.7, 0.1, 1 | Lo que entra |
| `bb_accelerate` | 0.3, 0, 0.8, 0.15 | Lo que sale |
| `bb_overshoot` | 0.3, 1.7, 0.5, 1 | Rebote suave (soltar, celebrar) |

`Motion`: `pressable(View)` (0,93 en 80 ms, rebote en 300 ms), `staggerIn(ViewGroup)` (10dp + fundido, 260 ms, 50 ms entre hijos), `countUp(TextView, from, to, formatter)`. Pulsacion por defecto: `animator/bb_press.xml` en `Widget.BBetter.Button*`, `FAB`, `Card` y `Chip`.

### Dibujables

| Dibujable / estilo | Que es |
|---|---|
| `bg_card_lit` | Tarjeta con luz: degradado vertical muy suave sobre `bb_surface_card` + filo superior de 1dp (`bb_card_lit_edge`). `bg_card` lo adopta, asi que toda tarjeta que use `bg_card` gana profundidad. `MaterialCardView` ignora los fondos: `Widget.BBetter.Card` solo suma la pulsacion |
| `bg_card_lit_tinted` | Igual sobre `bb_primary_container` |
| `bg_icon_box` + `Widget.BBetter.IconBox` | Caja de 36dp, radio 11dp, `bb_primary_container`, filo de luz |
| `bg_glow_sage`, `bg_glow_amber` | Halos radiales (alfa ~0,18 -> 0) tras el contenido de una tarjeta |
| `Widget.BBetter.BottomSheet` / `ThemeOverlay.BBetter.BottomSheetDialog` | Hoja inferior: radio superior de `ShapeAppearance.BBetter.Sheet`, fondo `bb_surface_card`; el asa la pone cada layout de hoja |

### Colores nuevos (alias en `colors.xml`)

La primitiva de cada uno, de día y de noche, está en los dos `colors.xml`; aquí solo para qué sirve.

| Alias | Para qué |
|---|---|
| `bb_card_lit_top` / `bb_card_lit_edge` | Luz suave de una tarjeta y su filo superior |
| `bb_glow_sage_start/end`, `bb_glow_amber_start/end` | Halos. El `sage` es transparente en los dos modos desde el rediseño |
| `bb_chart_grid`, `bb_chart_average` | Rejilla y línea de la media |
| `bb_heat_0..4` | Mapa de calor, de nada a mucho |
| `bb_cal_focus_1..3` | Días con concentración en el calendario, de menos a más |
| `bb_cat_1..4` | Categorías de un gráfico |
| `bb_skeleton_base` / `bb_skeleton_shine` | Esqueleto de carga y su brillo |

## 5. Drawable conventions

Selected drawables you should know about (all under [`res/drawable/`](../../app/src/main/res/drawable/)):

- `bg_card.xml` — `bb_surface_card` rectangle with `radius_card`. The standard card surface for non-`MaterialCardView` containers.
- `bg_chip_energy.xml` / `bg_chip_primary.xml` / `bg_chip_secondary.xml` — Pill chips (energy and primary map to `bb_primary`).
- `bg_play_button.xml` — Round background of the play button.
- `bg_widget_inset_pill.xml` — Forest (`bb_primary_container`) pill behind delta/status chips (u13b).
- `bg_calendar_day_selected.xml` (outline, `calendar_cell_inset`) / `bg_calendar_day_today.xml` (filled circle behind the day number) / `bg_calendar_focus_1..3.xml` (sage wash of the optional focus layer) / `bg_calendar_legend_focus.xml` (scale swatch, tinted per step) / `bg_calendar_week_bar.xml` + `bg_calendar_week_day_selected.xml` (Week strip) — Month-grid marks (u5).
- `bg_<area>_*.xml` — Per-screen backgrounds (`bg_project_*`, `bg_cycle_*`, `bg_progress_*`, `bg_blocking_*`, `bg_focus_*`), same naming as the strings/dimens areas.
- `ic_*_24.xml` — **Icon contract (u8):** every in-app vector carries `android:tint="?attr/colorControlNormal"` on the root (= `bb_on_surface_muted`) and paints its paths with `@color/bb_on_surface` (irrelevant under the `src_in` tint; no hex / `@android:color/white`). Override per use with `app:tint` / `app:drawableTint` / `setImageTintList` (e.g. `bb_on_primary` on the sage play button, `bb_on_surface` for nav chevrons); BottomNav / FAB tint through their `Widget.BBetter.*` style. **One family (2026-12-28):** drawn on a 24 grid with a 1.8 stroke, round caps and joins, corner radius about 2 and an outline, never a silhouette. Filled only when the fill means something: transport (play, stop, skip), rank (crown), flag colour, unread bell, «on» state. New icons follow those rules; do not paste a Material Symbols path next to them. Reused rather than duplicated: bell = `ic_notifications_empty_24`, add = `ic_add_24`, flame = `ic_flame_v2_24`.
- `ic_stat_bbetter.xml` — Notification small icon (the sprout). **No theme-attr tint on purpose:** SystemUI can't resolve `?attr` and only uses alpha. The accent comes from `setColor(bb_primary)`.
- `ic_*_v2_24.xml` — Older custom stroke set (home/calendar/flame/clock/cross/play/pause), same tint contract.
- `rounded_square.xml` — `bb_surface_card` + `radius_lg`. Window background of `RoundedDialog`; also still used by a few legacy stepper / segmented buttons.

### Naming rule

- `bg_*` for backgrounds.
- `ic_*_<n>` for icons sized `<n>` dp (almost always 24).
- Add the `_v2` suffix only when a new variant must coexist with an older one. Otherwise replace in place.

---

## 6. Themes ([`themes.xml`](../../app/src/main/res/values/themes.xml))

Day and night since the redesign. One theme tree, no runtime `setTheme()`:

- `Theme.BBetter` — parent `Theme.MaterialComponents.DayNight`. The mode comes from `AppearancePrefs`, applied in
  `DBMigration.onCreate` before any activity exists. Night tokens live in `values/colors.xml`, day ones in
  `values-notnight/colors.xml`; there is no `values-night/`. The icons of the system bars follow `@bool/bb_light_bars`.
  Changing the mode recreates the activity. Carries all colour roles, `colorControlNormal/Activated`,
  `elevationOverlayEnabled=false`, `android:textColorPrimary/Secondary/Hint*` (never `android:textColor`, see §2),
  `fontFamily` = `@font/bb_font` (overrides an appearance's family unless the widget style sets `fontFamily=@null`, see §2),
  `android:textViewStyle`, and the dialog hooks below.
- `Theme.BBetter.NoActionBar` — every activity in the manifest (and the `<application>` default).
  The splash uses it too (u23: window background `bb_surface`); `SplashTheme` no longer exists.
- Dialog hooks wired from `Theme.BBetter`: `alertDialogTheme` / `android:alertDialogTheme` →
  `ThemeOverlay.BBetter.Dialog.Alert`; `materialAlertDialogTheme` →
  `ThemeOverlay.BBetter.MaterialAlertDialog`; `bottomSheetDialogTheme` →
  `ThemeOverlay.BBetter.BottomSheetDialog` (sheet `backgroundTint` = `bb_surface_card`);
  `android:datePickerDialogTheme` / `android:timePickerDialogTheme` → `Theme.BBetter.PickerDialog`.
- `Theme.BBetter.PickerDialog` — framework pickers (`android.app.DatePickerDialog` /
  `TimePickerDialog`). Must stay on a **framework** parent (`@android:style/Theme.Material.Dialog`):
  under MaterialComponents the framework OK/Cancel buttons render invisible. Sage accent and
  buttons (`Widget.BBetter.PickerDialogButton`), `bb_surface_card` background, headers / clock face
  on `bb_surface_raised` (`Widget.BBetter.DatePicker` / `Widget.BBetter.TimePicker`). Pass it
  explicitly: `new DatePickerDialog(ctx, R.style.Theme_BBetter_PickerDialog, …)`.
- Custom dialogs: `RoundedDialog` / `RewardDialog` (see §4), both on `Base.Theme.BBetter.Dialog`.

### Rule of thumb

New activity → `Theme.BBetter.NoActionBar` in the manifest. New dialog → `RoundedDialog`; new picker
→ `Theme.BBetter.PickerDialog`. Never `setTheme()` at runtime, never parent on
`Theme.MaterialComponents.Light*` (the token audit counts `setTheme(`).

---

## 7. Layout patterns

Common patterns you'll see across `res/layout/`:

- **Vertical `LinearLayout` inside a `ScrollView`** for any screen with a column of cards (see [`fragment_home.xml`](../../app/src/main/res/layout/fragment_home.xml)). Use `android:fillViewport="true"` and `android:scrollbars="none"`.
- **Card surface** = `MaterialCardView` (gets `Widget.BBetter.Card` from the theme), or a `FrameLayout` / `LinearLayout` with `android:background="@drawable/bg_card"` + padding. No elevation (tonal design; `elevation_card` = 0dp).
- **Form row** = `BBetter.CardFormRow` + `.Title` / `.Value` inside a card, see `activity_create_event.xml` / `activity_create_task.xml`.
- **Toolbar overlay** = `toolbar_close_or_save.xml`, shared by the event and task forms (48dp touch areas via `bg_close_circle_touch` / `bg_save_pill_touch`).
- **Stepper** = `StepperView` (widget layer); **toggle rows** in popups use `Widget.BBetter.Switch`.
- **Secondary screens** use `topBar` (`MaterialToolbar`) and hide `nav_view`; only the 5 tabs show the bottom bar. Touch targets are at least 48dp (insets via `*_touch` drawables when the visual is smaller).
- **Compose widgets, not views**: lists of stats → `StatTileView` / `ProgressRowView` / `LimitLineView`, headers → `SectionHeaderView`, period selection → `SegmentedControlView` + `PeriodNavigatorView`.

---

## 8. Quick checklist before merging a UI change

- [ ] No new raw hex colours, dp/sp, or font-family declarations — all via tokens.
- [ ] No references to the deleted legacy palette names (`azul`, `verde`, `purple_500`, `white`, `black`…); `python .claude/scripts/token_audit.py --baseline .claude/scripts/token_audit_baseline.json` stays at its baseline (every category but one `textsize_literal_sp` is 0).
- [ ] Themes parent on `Theme.BBetter*` (or `RoundedDialog` / `Theme.BBetter.PickerDialog` for dialogs). No `setTheme()`.
- [ ] If a value isn't in `dimens.xml` / `colors.xml` / `styles_typography.xml`, add it there before referencing.
- [ ] `tools:text` previews stay in sync with `@string/*` (don't leave stale placeholders).
- [ ] Strings live in `strings.xml` or `strings_<area>.xml` (EN **and** ES), not inline.
- [ ] `./gradlew lint` is green; review `UnusedResources` after deleting a screen.

## 9. Charts, celebration and large text (mejora-visual, 2026-11-11)
- Chart views live in `ui/common/chart/` and take colours from the `bb_*` aliases (grid, average, heat ramp, categorical app colours); they never hardcode hex. Figures use `fontFeatureSettings="tnum"`; data labels are never ellipsized (one-word labels in narrow cells, two lines elsewhere).
- Everything that animates asks `Motion.enabled(context)` / `Motion.duration(...)` (`ui/common/motion/Motion`), so with system animations off the final state is drawn at once.
- Large text: screens were walked at font_scale 1.3; touch targets are 48dp (`touch_target_min`), the visible disc may be smaller through an `<inset>` drawable.
