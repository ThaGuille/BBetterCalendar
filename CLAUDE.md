# CLAUDE.md

Guidance for Claude Code (claude.ai/code) working in this repository. **These rules override defaults — follow them exactly.**

## Project Overview

BBetterCalendar is an Android productivity app: Pomodoro timer + habit streaks + calendar for events / tasks / reminders. Single-module Java project (`com.example.bbettercalendar`).

## Tech Stack (canonical numbers — match `app/build.gradle`)

- **Language:** Java 8 (source/target compat 1.8). The only Kotlin is the vendored WeekView (`ui/calendar/weekview/`, 35 files); Kotlin plugin 2.3.21 (Firebase ships Kotlin 2.x metadata).
- **Architecture:** MVVM + Hilt DI + Room + LiveData
- **Min / target / compile SDK:** 24 / 36 / 36
- **Build:** AGP 8.13.2, Gradle wrapper 8.13
- **Key libs:** Hilt 2.51.1, Room 2.6.1, Navigation 2.5.3, Material 1.9.0, Gson 2.9.1, Kizitonwose Calendar 2.5.4, Firebase BoM 35.0.2 (auth, firestore, database, functions)
- **Pin:** Do not upgrade `com.google.android.material` past `1.9.0` (the `material` line in `app/build.gradle`).

## Environment

The repo is worked on from **two machines**: check the OS you are on (the session's platform) and use that column. Commands elsewhere in these docs are written for Windows unless they say otherwise.

| | Windows 11 | Linux (Ubuntu) |
|---|---|---|
| **Shell** | Git Bash (the Bash tool) by default; PowerShell 5.1 for the `.ps1` scripts — no `&&` / `\|\|`; chain with `; if ($?) { B }` | bash |
| **Paths** | backslashes (`app\src\main\...`); forward slashes work in most tools | forward slashes |
| **Gradle** | `.\gradlew.bat <task>` (`./gradlew` via Git Bash also works) | `./gradlew <task>` |
| **adb** | on PATH | usually not on PATH: `python3 .claude/skills/adb-ui-test/scripts/bbadb.py adb <args>` (SDK in `~/Android/Sdk`) |
| **adb-ui-test scripts** | `scripts\*.ps1` | `scripts/bbadb.py` (same flows and recordings; `run-steps` runs a whole steps file) |
| **Emulator lease** | `.claude\scripts\emulator-lease.ps1`; one command on a free emulator: `python .claude\scripts\with-emulator.py [--install] -- "<cmd>"` (`--install` = installDebug once per commit) | `python3 .claude/scripts/emulator-lease.py`; `python3 .claude/scripts/with-emulator.py [--install] -- "<cmd>"` |
| **Hooks** | `.ps1` | `.sh` / `.py` twin |

Hooks pick their implementation through [`.claude/hooks/run-hook.js`](.claude/hooks/run-hook.js) (`<name>.js` in-process on every OS when there is one; otherwise `.ps1` on Windows, `.sh`/`.py` elsewhere). When you change a hook or an adb script, change its twin too.

Full PowerShell / `gradlew.bat` / `adb` reference (Windows): [`.claude/docs/windows_commands.md`](.claude/docs/windows_commands.md).

## Build & Test Commands

```powershell
.\gradlew.bat assembleDebug        # build debug APK
.\gradlew.bat assembleRelease      # build release APK
.\gradlew.bat test                 # JVM unit tests
.\gradlew.bat connectedAndroidTest # instrumented (Espresso) tests
.\gradlew.bat lint                 # lint
.\gradlew.bat clean                # clean
```

Use the [`bb-build`](.claude/skills/bb-build/SKILL.md) skill or invoke directly. If a build hangs: `.\gradlew.bat --stop` then retry.

## Project rules

### 1. Plans live in `.claude/plans/`

Any design or implementation plan you produce (an `ExitPlanMode` payload, a written proposal, or a multi-step approach the user wants persisted) is saved as a Markdown file under:

```
.claude/plans/<kebab-slug>.md
```

- Use the [`save-plan`](.claude/skills/save-plan/SKILL.md) skill, or write the file directly following the same template.
- Slug is short and descriptive (`add-reminder-popup.md`), not random words.
- File header has `Status:` (proposed / in progress / merged / abandoned), `Created:`, `Last updated:`.
- Don't delete old plans — update the status line instead.
- Don't write plans inline into CLAUDE.md or PR descriptions; link to the file.

### 2. Style tokens are mandatory for new UI

New layouts, drawables, and themes must use the `bb_*` semantic palette and `TextAppearance.BBetter.*` typography. The legacy palette (`azul`, `verde`, `purple_500`, `white`, `black`…) was deleted in u24; don't reintroduce it (the audit and the hook flag those names). New strings/dimens/styles of a screen go in its own `values/strings_<area>.xml` (+ `values-es`), `dimens_<area>.xml`, `styles_<area>.xml`. Full rules: [`.claude/docs/style_guide.md`](.claude/docs/style_guide.md).

### 3. Threading

DB / disk work runs on `ExecutorService`. UI updates from background go through `LiveData.postValue(...)`, never `setValue(...)`. Observe with `getViewLifecycleOwner()` inside Fragments. See [`.claude/docs/architectural_patterns.md`](.claude/docs/architectural_patterns.md).

### 4. Entity creation

Build `CalendarEntry` via `CalendarEntry.EventBuilder` and call `.build()`. Direct field assignment skips defaults.

### 5. Don't normalise mixed-language comments

Spanish, Catalan, and English comments coexist on purpose. Don't auto-translate them.

### 6. Schema bumps wipe the DB

`AppDatabase` uses `fallbackToDestructiveMigration()`. Bumping `@Database(version)` wipes user data unless you also add real `Migration` objects. If real migration is needed, follow [`.claude/docs/workflows.md`](.claude/docs/workflows.md) §7.

### 7. Verify big runtime changes on the emulator

After a **substantial** change to UI or runtime behaviour (a plan-driven
implementation — *not* a small bug fix), verify the app actually runs before declaring it
done. **Don't trust the compiler alone.** Delegate to the [`ui-tester`](.claude/agents/ui-tester.md)
subagent, which drives the running emulator via the [`adb-ui-test`](.claude/skills/adb-ui-test/SKILL.md)
flow (build → install → navigate by resource-id → scan `logcat -b crash` for `FATAL EXCEPTION`)
in an isolated context. The `adb-ui-test` skill runs **inline** and does not spawn the subagent
itself — go through `ui-tester` to keep the XML dumps/logcat out of the main conversation.

This rule is **enforced** by the `Stop` hook `verify-ui-reminder.ps1`: it fires once when the
uncommitted runtime diff (`git diff HEAD` over `app/src/main` java + layout + nav) crosses a size
threshold **and** an emulator is attached, blocking the stop with an instruction to verify. Small
fixes, clean trees, and "no device" stay silent; it re-arms after you commit. Thresholds are
tunable via `BB_UI_VERIFY_LINES` / `BB_UI_VERIFY_FILES`. This hook is the **standing
authorization** to launch the `ui-tester` subagent for this workflow.

### 8. Finished work goes straight to `main`, pushed, without asking

When a task that changed files is finished, commit it, bring it into `main` (fast-forward when
possible; no pull requests) and `git push origin main`. Don't ask first: this rule is the user's
**standing authorization** to commit, merge and push. Then say in one line what was pushed.

Hold the push, and say why, only when:

- an important decision is still the user's to make;
- a check failed or could not be run (build, tests, lint, emulator, review), or a bug you found is still open;
- something is left for the user to review or try before it should ship.

If the push gate asks for a review, run it, fix what it finds and push. Stage only the files of your
own task: other chats may have uncommitted work in the same tree. Never force-push `main`.

## Knowledge index — `.claude/docs/`

Open the file that matches the task before guessing:

| File | When to open it |
|---|---|
| [`architecture.md`](.claude/docs/architecture.md) | Stack table, layer diagram, nav graph, system topology — pointer to the system docs below for per-package detail |
| [`architectural_patterns.md`](.claude/docs/architectural_patterns.md) | Threading, DI wiring, DAO conventions, LiveData, popup pattern, type converters, builder pattern |
| [`style_guide.md`](.claude/docs/style_guide.md) | Palette, typography, dimens, drawables, themes, layout patterns |
| [`workflows.md`](.claude/docs/workflows.md) | Recipes: add popup / entity / screen / colour / schema migration / vendoring |
| [`common_errors.md`](.claude/docs/common_errors.md) | Symptom → root cause → fix tables (build, Room, Hilt, popups, calendar, timer) |
| [`windows_commands.md`](.claude/docs/windows_commands.md) | PowerShell, `gradlew.bat`, `adb`, AVD reference |
| [`android_studio.md`](.claude/docs/android_studio.md) | IDE-specific tips: sync, run, logcat, database inspector, AVD |
| [`harness.md`](.claude/docs/harness.md) | **Operating manual** for the AI harness: skills, subagents, hooks, and the reusable `claude-harness` plugin — what to type, what's automatic |

### System docs — `.claude/docs/systems/`

Per-runtime-subsystem living docs (intent, async/manifest wiring, invariants, contracts) — open the one matching the task, not `architecture.md`, for implementation detail:

| System | Doc | Open for |
|---|---|---|
| Data model | [`data-model.md`](.claude/docs/systems/data-model.md) | Room entities/DAOs, DB version + migrations, AppRule contract table |
| App usage limits | [`app-limits.md`](.claude/docs/systems/app-limits.md) | Bloqueo tab, usage measurement, warn alarms, accessibility-service blocking |
| Progress screen | [`progress-screen.md`](.claude/docs/systems/progress-screen.md) | Summary, charts, All progress |
| Pomodoro timer | [`pomodoro-timer.md`](.claude/docs/systems/pomodoro-timer.md) | Timer state machine, session persistence, background-fail grace |
| Calendar | [`calendar.md`](.claude/docs/systems/calendar.md) | Month/week views, `CalendarEntry`, event reminders |
| Notifications | [`notifications.md`](.claude/docs/systems/notifications.md) | Channels, `BBetterNotifier`, permission gate |
| Startup & config | [`startup-config.md`](.claude/docs/systems/startup-config.md) | `SplashActivity` boot sequence, `ConfigurationManager` |
| Projects | [`projects.md`](.claude/docs/systems/projects.md) | Single Projects screen (sections, subtasks, tags, areas, quick add, task editor, agenda), `Project` entity, `projectId` on `CalendarEntry`, Focus link, repeat in projects |
| UI placeholders | [`ui-placeholders.md`](.claude/docs/systems/ui-placeholders.md) | Ledger of designed UI that shows mock/approximate data (`PLACEHOLDER(ui-placeholders#id)` markers); social mock behind `BuildConfig.FEATURE_SOCIAL_MOCK` (`social/`) |
| Social (accounts + friends) | [`social.md`](.claude/docs/systems/social.md) | Age gate, sign-in (Google / email), profile + `@usuario`, `deleteAccount`, Firestore rules, flags, Emulator Suite workflow (F1); friends, requests, invitations (link / QR / App Link), reports, Functions, `actor.js`, physical phone (F2) |

Excluded (owned elsewhere): `popups`/`helpers`/`feedback` (see `architectural_patterns.md`). **Code wins on conflict** — if a doc drifts, fix it and bump its `Last verified:` date.

## Skills — `.claude/skills/`

Project-level skills (invokable with `/bb-build`, `/save-plan`, `/check`):

| Skill | Purpose |
|---|---|
| [`bb-build`](.claude/skills/bb-build/SKILL.md) | Run gradle on Windows correctly. Handles common build failures. |
| [`save-plan`](.claude/skills/save-plan/SKILL.md) | Persist a plan to `.claude/plans/<slug>.md` with the right header. |
| [`check`](.claude/skills/check/SKILL.md) | On-demand build/lint/test verification (manual — there is no gradle-on-stop hook). |

### Design skills (vendored)

**Full guide + routing table: [`.claude/skills/README.md`](.claude/skills/README.md).** Read it
before reaching for one of these — the lanes are deliberate and were carved to stop them
fighting each other.

| Skill | Lane |
|---|---|
| [`impeccable`](.claude/skills/impeccable/SKILL.md) | **Design authority for this repo.** Default for any visual request. 23 verbs (`shape`, `critique`, `audit`, `polish`, `animate`, `layout`, `typeset`, `colorize`, `delight`, `onboard`, `harden`, `clarify`…). Decides and edits. |
| [`ui-ux-pro-max`](.claude/skills/ui-ux-pro-max/SKILL.md) | **Lookup only.** Offline database of palettes, font pairings, styles, charts, icons, UX guidelines. Supplies values; never decides direction. |
| [`material-3`](.claude/skills/material-3/SKILL.md) | **MD3 spec authority.** Colour roles, type scale, shape, elevation, motion tokens. Its code samples are Compose — translate, never paste. |
| [`image-to-code`](.claude/skills/image-to-code/SKILL.md) | Fires when a **reference screenshot** is supplied. Extracts a system → `bb_*` tokens → XML. |
| [`mobile-mockup`](.claude/skills/mobile-mockup/SKILL.md) | Generates **images** of Android screen concepts. No code. **Needs an image model the CLI lacks — not runnable here; use `stitch-*`.** |
| [`brandkit`](.claude/skills/brandkit/SKILL.md) | Generates **images** of logos / brand boards / app icons. No code. Same image-model limit as `mobile-mockup`. |
| `stitch-*` (6 skills: `taste-design`, `manage-design-system`, `enhance-prompt`, `generate-design`, `upload`, `design-md`) | **Visual-reference generator** via the Google Stitch MCP (`MOBILE` only). Output is never shipped as code. Setup: [`stitch-setup.md`](.claude/docs/stitch-setup.md). Inputs: [`.claude/references/inspiration/`](.claude/references/inspiration/README.md). |

Reference libraries (knowledge, not invokable) live in [`.claude/references/`](.claude/references/):
`interaction-design/` (22 docs — motion, feedback, loading, gestures, state machines, UX laws),
`visual-critique/` (7 critique lenses), `design-systems/` (74 real brand `DESIGN.md` files).

> These are **vendored copies carrying local edits**: rewritten `description` fields that make routing
> work, plus a PROJECT OVERRIDE block in `impeccable`, `mobile-mockup` and the `stitch-*` skills.
> Re-cloning upstream destroys them. See the
> Maintenance section of the skills README.

## Subagents — `.claude/agents/`

Each subagent re-reads its context and reports back, so do work that takes a handful of tool calls
(a lookup, a few edits, a simple check) in the main session. Delegate when the work is large and
independent, or when its raw output would flood the conversation; rule #7 is the standing case.
Each agent's `description` says what it is for.
Each runs in an isolated context window and returns a summary; they don't nest. Invoke explicitly
with e.g. "use the code-reviewer subagent".

| Agent | Role |
|---|---|
| [`explorer`](.claude/agents/explorer.md) | Read-only code search/trace; codegraph-first; returns `file:line` summaries. |
| [`planner`](.claude/agents/planner.md) | Read-only; turns a goal into a step plan (opus). |
| [`code-reviewer`](.claude/agents/code-reviewer.md) | Read-only diff review vs CLAUDE.md rules (local; cloud review = `/code-review`). |
| [`test-writer`](.claude/agents/test-writer.md) | Writes JUnit/Espresso tests; may edit test sources + run `test`. |
| [`ui-tester`](.claude/agents/ui-tester.md) | Runs a UI flow on the emulator over adb and reports pass/fail (rule #7). |

## Hooks — `.claude/settings.local.json` + `.claude/hooks/`

| Event | Script | Behavior |
|---|---|---|
| PostToolUse (Edit/Write/MultiEdit) | `check-legacy-palette.js` (one file for every OS, run inside `run-hook.js`) | **Warn-only**, non-blocking: flags design-token violations added to a `.java`/`.kt`/`.xml` edit (legacy palette, hex in layout/drawable, white/black, literal sp, `@font/`, `fraunces`, `setTheme(`; same categories as `.claude/scripts/token_audit.py`) (rule #2). |
| SessionStart | `session-context.ps1` / `.sh` | Injects key rule reminders into the session. |
| Stop | `verify-ui-reminder.ps1` / `.sh` | **Blocking-once**: when the uncommitted runtime diff is *big* (not a small fix) and an emulator is attached, blocks the stop with an instruction to verify via the `ui-tester` subagent (rule #7). Silent on small/clean/no-device; re-arms after commit. |

> Hook commands in `settings.local.json` (committed) are `node "$CLAUDE_PROJECT_DIR/.claude/hooks/run-hook.js" <name>`: one command for both OSes; the dispatcher runs `<name>.js` when there is one, otherwise the `.ps1` on Windows and the `.sh`/`.py` twin elsewhere.

## Key directories

| Path | Purpose |
|---|---|
| `app/src/main/java/.../ui/` | MVVM screens: `home/`, `focus/`, `calendar/`, `progress/`, `blocking/` (the Bloqueo tab), `screentime/` (app detail), `projects/` (subpackages `quickadd/`, `editor/`, `form/`, `tags/`, `picker/`, `agenda/`, `list/`); `common/` = reusable widgets (`widget/`), the chart kit (`chart/`: `ChartStyler` + hand-drawn chart views) and motion (`motion/`: `Motion`, `ScreenTransitions`) |
| `app/src/main/java/.../calendarEntries/` | `CalendarEntry` entity + `EventBuilder`, `AddEventActivity` |
| `app/src/main/java/.../configuration/` | `Configuration` entity, `ConfigurationManager`, `SplashActivity`, Hilt modules |
| `app/src/main/java/.../database/` | `AppDatabase` (v20, real migrations up to `MIGRATION_19_20` + destructive fallback; what each migration does is in [`data-model.md`](.claude/docs/systems/data-model.md); schema exported to `app/schemas/`), `DBConverter`, `DBMigration` (Application class) |
| `app/src/main/java/.../stats/` | `Stats`, `DailyStat`, `FocusEvent`, `AppRule`, `ConsentRecord` entities + DAOs |
| `app/src/main/java/.../devicecalendar/` | Phone calendar: `DeviceCalendarWriter` (saves BBetter events there, off by default), `PhoneEventExtras` (project, tag, note, done, focus on a phone event), `LinkReconciler`; reading: `DeviceCalendarSource` (CalendarContract + ContentObserver), `DeviceCalendarRepository` (@Singleton, third source of `CalendarViewModel`), `DeviceCalendarPrefs` (SharedPreferences), `DeviceEvent`, `DeviceCalendar`, `DeviceEventTimes`; sheet UI in `ui/calendar/device/` (see `systems/calendar.md`) |
| `app/src/main/java/.../usage/` | Usage measurement (`UsageStatsRepository`) + `limits/` (alarm-based warn pipeline) |
| `app/src/main/java/.../limits/` | Interval (tramo) limit rules in pure Java (`LimitEvaluator`, `Tramo`, `RuleValidator`, injected `LimitClock`) + `data/` (`limit_rule` / `usage_limit` / `limit_pause` entities, `LimitRulesDao`, `LimitRulesRepository`) (see `systems/app-limits.md`) |
| `app/src/main/java/.../blocking/` | Accessibility-service enforcement (cover overlay / bounce-to-home) |
| `app/src/main/java/.../notifications/` | Channels, `BBetterNotifier`, permission gate + per-feature notifiers (`focus/`, `usage/`, `event/`, `project/`, `task/` = task-start notification: `TaskStartReceiver`, `TaskStartScheduler`) |
| `app/src/main/java/.../projects/` | `Project`, `ProjectSection`, `TaskSubtask`, `Tag` entities + DAOs, repositories (`ProjectsRepository`, `ProjectTasksRepository`, `TagRepository`), `ProjectLifecycle`, `TaskAlarms`; `domain/` = pure-Java rules (`TaskDraft`, `TaskOrdering`, `NextTaskRule`, `TodayBadge`...) |
| `app/src/main/java/.../social/` | Social behind `BuildConfig.FEATURE_SOCIAL_MOCK` (mock) and `FEATURE_SOCIAL` (real): `SocialFeature`, `SocialRepository` (one `getSnapshot()`: `FirebaseSocialRepository` / mock / empty), Hilt `SocialModule`; F1 accounts behind `FEATURE_SOCIAL` in `account/` and `profile/`; F2 friends in `common/` (`SerialExecutor`, `WatchedListener`, `Backoff`), `friends/` (`FriendsRepository`, `ReportRepository`, `*Writes`) and `invite/` (`InviteRepository`, `InviteCodes`, `QrMatrix`, `InstallReferrerReader`); F3 stats in `stats/` (`StatsPublisher`, `StatsComputer`, `StatsWrites`, `WeekKey`, `RankingCalculator`, `RankingRepository`); F4 presence in `presence/` (`PresencePublisher`, `PresenceTransitions`, `PresenceWrites`, `PresenceSharing`, `PresenceMapping`, `Rtdb*Backend`); F5 interaction in `inbox/` (`InboxRepository`), `interaction/` (`InteractionRepository`, `NudgeEligibility`) and `push/` (`PushTokenRegistrar`, `FriendsMessagingService`, `FriendsPushHandler`) (see `systems/social.md`); L gate in `block/` (`BlockRepository`: block, blocked list, unblock), `firebase/AppCheckPolicy` + `AppCheckInstaller` (App Check) and `push/FriendsNotificationsCleaner`; `firebase/FirebaseModule` (Hilt, 4 Firebase clients, emulator switch, `FIREBASE_EMULATOR_HOST`) |
| `firebase/` | Backend of the social system (D-016): Firestore / RTDB rules (F1 + F2), Functions (`deleteAccount`, `onFriendRequestAccepted`, `removeFriend`), rules and integration tests, `tests/tools/actor.js`, Hosting emulator files, `scripts/adb-reverse.ps1`, `scripts/run-tests.sh` (the test suite: timeout, retry, port blocks), Emulator Suite config. Commands in its `README.md` (needs JDK 21 for the CLI) |
| `app/src/main/java/.../helpers/` | `FormatHelper`, `ScreenHelper`, `ToolbarHelper`, toolbar listener interfaces |
| `app/src/main/java/.../popups/` | `PopupHelper` + the dialog and bottom-sheet fragments |
| `app/src/main/java/.../feedback/` | `HapticFeedback`, `SoundFeedback` |
| `app/src/main/res/navigation/` | Bottom-nav graph (Home, Progress, Calendar, Projects, Blocking) + secondary destinations |
| `app/src/main/res/values/` | `colors.xml` (palette), `themes.xml`, `styles_typography.xml`, `style.xml`, `dimens.xml`, `strings.xml` |
| `.claude/docs/` | Knowledge base (see index above) |
| `.claude/docs/systems/` | Per-runtime-subsystem living docs (see System docs table above) |
| `.claude/plans/` | Saved design plans. `sistema-social.md` is the **entry point of the social system** (progress board); phase plans are `social-fN-*.md` |
| `docs/social/` | Social system guide: research, product, architecture, compliance, future, decision log (`D-xxx`). Work protocol in its `README.md` |
| `.claude/references/` | Design knowledge libraries: `interaction-design/`, `visual-critique/`, `design-systems/` |
| `.claude/skills/` | Project-level skills |
| `.claude/agents/` | Subagent definitions (explorer, planner, code-reviewer, test-writer, ui-tester) |
| `.claude/hooks/` | Hook scripts, run through `run-hook.js` and referenced by `settings.local.json` |
| `.claude/harness-marketplace/` | Reusable `claude-harness` plugin + marketplace (Phase 4) — install in new apps |
