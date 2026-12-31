# BBetterCalendar — Architecture

Single-module Android app written in **Java 8** that combines a Pomodoro-style study timer with a calendar for managing events, tasks, and reminders. Tracks daily study time, streaks, phone/app usage, and usage limits.

For per-package class tables, flow walkthroughs, and invariants, see the **system docs** under
[`.claude/docs/systems/`](systems/) — listed in
[`CLAUDE.md`](../../CLAUDE.md). This file stays at the "how the pieces fit together" altitude.

---

## Stack

Java 8 with Views and ViewBinding (no Compose), Hilt, Room, LiveData, Navigation, one `:app` module. The only Kotlin is
the vendored WeekView in `ui/calendar/weekview/`. Versions are in [`app/build.gradle`](../../app/build.gradle) and
[`build.gradle`](../../build.gradle); the database version is in `AppDatabase`. They are not repeated here because the
copies went stale.

`com.google.android.material` stays at 1.9.0, `appcompat` at 1.6.1 and Kizitonwose at 2.5.4 on purpose; the
comments in `app/build.gradle` say why.

---

## Package map

`.../` is `app/src/main/java/com/example/bbettercalendar/`.

| Path | Purpose |
|---|---|
| `.../ui/` | MVVM screens: `home/`, `focus/`, `calendar/`, `progress/`, `blocking/` (the Bloqueo tab), `screentime/` (app detail), `projects/` (subpackages `quickadd/`, `editor/`, `form/`, `tags/`, `picker/`, `agenda/`, `list/`); `common/` = reusable widgets (`widget/`), the chart kit (`chart/`: `ChartStyler` + hand-drawn chart views) and motion (`motion/`: `Motion`, `ScreenTransitions`) |
| `.../calendarEntries/` | `CalendarEntry` entity + `EventBuilder`, `AddEventActivity` |
| `.../configuration/` | `Configuration` entity, `ConfigurationManager`, `SplashActivity`, Hilt modules |
| `.../database/` | `AppDatabase` (v21, real migrations up to `MIGRATION_20_21` (additive: `calendarEntry.pomodoroOnly`; before it `MIGRATION_19_20`, link of a `calendarEntry` with a phone calendar event; before it `MIGRATION_18_19`, data only, drops the limit rules of untracked apps, `MIGRATION_17_18`, additive `calendarEntry.deadlineMillis`, `MIGRATION_16_17`, `DBMigration.migration16To17()`, which backfills `limit_rule` / `usage_limit` from `app_rule` and seeds the `@phone` rule, and `MIGRATION_15_16`, `DBMigration.migration15To16(Context)`) + destructive fallback; schema exported to `app/schemas/`), `DBConverter`, `DBMigration` (Application class) |
| `.../stats/` | `Stats`, `DailyStat`, `FocusEvent`, `AppRule`, `ConsentRecord` entities + DAOs |
| `.../devicecalendar/` | Phone calendar: `DeviceCalendarWriter` (saves BBetter events there, off by default), `PhoneEventExtras` (project, tag, note, done, focus on a phone event), `LinkReconciler`; reading: `DeviceCalendarSource` (CalendarContract + ContentObserver), `DeviceCalendarRepository` (@Singleton, third source of `CalendarViewModel`), `DeviceCalendarPrefs` (SharedPreferences), `DeviceEvent`, `DeviceCalendar`, `DeviceEventTimes`; sheet UI in `ui/calendar/device/` (see `systems/calendar.md`) |
| `.../usage/` | Usage measurement (`UsageStatsRepository`) + `limits/` (alarm-based warn pipeline) |
| `.../limits/` | Interval (tramo) limit rules in pure Java (`LimitEvaluator`, `Tramo`, `RuleValidator`, injected `LimitClock`) + `data/` (`limit_rule` / `usage_limit` / `limit_pause` entities, `LimitRulesDao`, `LimitRulesRepository`) (see `systems/app-limits.md`) |
| `.../blocking/` | Accessibility-service enforcement (cover overlay / bounce-to-home) |
| `.../notifications/` | Channels, `BBetterNotifier`, permission gate + per-feature notifiers (`focus/`, `usage/`, `event/`, `project/`, `task/` = task-start notification: `TaskStartReceiver`, `TaskStartScheduler`) |
| `.../projects/` | `Project`, `ProjectSection`, `TaskSubtask`, `Tag` entities + DAOs, repositories (`ProjectsRepository`, `ProjectTasksRepository`, `TagRepository`), `ProjectLifecycle`, `TaskAlarms`; `domain/` = pure-Java rules (`TaskDraft`, `TaskOrdering`, `NextTaskRule`, `TodayBadge`...) |
| `.../social/` | Social behind `BuildConfig.FEATURE_SOCIAL_MOCK` (mock) and `FEATURE_SOCIAL` (real): `SocialFeature`, `SocialRepository` (one `getSnapshot()`: `FirebaseSocialRepository` / mock / empty), Hilt `SocialModule`; F1 accounts behind `FEATURE_SOCIAL` in `account/` and `profile/`; F2 friends in `common/` (`SerialExecutor`, `WatchedListener`, `Backoff`), `friends/` (`FriendsRepository`, `ReportRepository`, `*Writes`) and `invite/` (`InviteRepository`, `InviteCodes`, `QrMatrix`, `InstallReferrerReader`); F3 stats in `stats/` (`StatsPublisher`, `StatsComputer`, `StatsWrites`, `WeekKey`, `RankingCalculator`, `RankingRepository`); F4 presence in `presence/` (`PresencePublisher`, `PresenceTransitions`, `PresenceWrites`, `PresenceSharing`, `PresenceMapping`, `Rtdb*Backend`); F5 interaction in `inbox/` (`InboxRepository`), `interaction/` (`InteractionRepository`, `NudgeEligibility`) and `push/` (`PushTokenRegistrar`, `FriendsMessagingService`, `FriendsPushHandler`) (see `systems/social.md`); L gate in `block/` (`BlockRepository`: block, blocked list, unblock), `firebase/AppCheckPolicy` + `AppCheckInstaller` (App Check) and `push/FriendsNotificationsCleaner`; `firebase/FirebaseModule` (Hilt, 4 Firebase clients, emulator switch, `FIREBASE_EMULATOR_HOST`) |
| `firebase/` | Backend of the social system (D-016): Firestore / RTDB rules (F1 + F2), Functions (`deleteAccount`, `onFriendRequestAccepted`, `removeFriend`), rules and integration tests, `tests/tools/actor.js`, Hosting emulator files, `scripts/adb-reverse.ps1`, `scripts/run-tests.sh` (the test suite: timeout, retry, port blocks), Emulator Suite config. Commands in its `README.md` (needs JDK 21 for the CLI) |
| `.../welcome/` | Welcome for new installs and what follows the first session: pure rules, `WelcomePrefs`, `WelcomeSetup`; UI in `ui/welcome/`, permission explanations and rows in `ui/permissions/` (see `systems/welcome.md`) |
| `.../helpers/` | `FormatHelper`, `ScreenHelper`, `ToolbarHelper`, toolbar listener interfaces |
| `.../popups/` | `PopupHelper` base + 6 concrete dialog fragments |
| `.../feedback/` | `HapticFeedback`, `SoundFeedback` |
| `app/src/main/res/navigation/` | Bottom-nav graph (Home, Progress, Calendar, Projects, Blocking) + secondary destinations |
| `app/src/main/res/values/` | `colors.xml` (palette), `themes.xml`, `styles_typography.xml`, `style.xml`, `dimens.xml`, `strings.xml` |

---

## Layer diagram

```mermaid
graph TD
    subgraph presentation [Presentation Layer]
        SplashAct["SplashActivity"]
        MainAct["MainActivity"]
        AddEventAct["AddEventActivity"]
        HomeFrag["HomeFragment"]
        CalMonthFrag["CalendarFragmentMonth"]
        CalWeekFrag["CalendarFragmentWeek"]
        ProgressFrag["ProgressFragment"]
        AppPicker["AppPickerActivity"]
        ProjectsFrag["ProjectsFragment"]
        Popups["DialogFragments: Alert, Timer, Notifications, Repetition, Description, Message, AppLimit, UsageDisclosure"]
    end

    subgraph viewmodels [ViewModels]
        HomeVM["HomeViewModel"]
        CalVM["CalendarViewModel"]
        ProgVM["ProgressViewModel"]
        ProjVM["ProjectsViewModel"]
    end

    subgraph domain [Domain / Controllers]
        ConfigMgr["ConfigurationManager (singleton)"]
        ItemMapper["CalendarItemMapper / ColorResolver"]
        UsageRepo["UsageStatsRepository"]
        BlockEngine["BlockDecisionEngine"]
        LimitChecker["UsageLimitChecker / Scheduler"]
    end

    subgraph data [Data Layer -- Room]
        AppDB["AppDatabase (singleton)"]
        EntryDAO["CalendarEntryDAO"]
        StatsDAO["StatsDAO / DailyStatDAO / FocusEventDAO"]
        ConfigDAO["ConfigurationDAO"]
        AppRuleDAO["AppRuleDAO / ConsentRecordDAO"]
    end

    SplashAct --> AppDB
    SplashAct --> MainAct
    MainAct --> HomeFrag
    MainAct --> CalMonthFrag
    MainAct --> ProgressFrag
    MainAct --> ProjectsFrag
    HomeFrag --> HomeVM --> StatsDAO
    HomeVM --> ConfigMgr --> ConfigDAO
    CalMonthFrag --> CalVM --> EntryDAO
    CalWeekFrag --> CalVM
    AddEventAct --> EntryDAO
    ProgressFrag --> ProgVM
    ProgVM --> StatsDAO
    ProgVM --> AppRuleDAO
    ProgVM --> UsageRepo
    AppPicker --> AppRuleDAO
    LimitChecker --> AppRuleDAO
    LimitChecker --> UsageRepo
    BlockEngine --> AppRuleDAO
    BlockEngine --> UsageRepo
    AppDB --> EntryDAO
    AppDB --> StatsDAO
    AppDB --> ConfigDAO
    AppDB --> AppRuleDAO
```

Background/OS-integration components (services, receivers, alarms, notification channels) are
covered in the System topology diagram below and each owning system doc, not duplicated here.

---

## System topology

Seven runtime subsystems (each documented in [`.claude/docs/systems/`](systems/)) share two data
hubs: `AppRule` (tracked-app + limit/enforce state) and `UsageStatsRepository` (raw foreground-time
reads). Both `app-limits.md`'s alarm-poll checker and its accessibility-service block engine read
these **independently** — no shared cache between the two pipelines.

```mermaid
graph LR
    DataModel["data-model.md<br/>(Room)"]
    StartupConfig["startup-config.md"]
    Pomodoro["pomodoro-timer.md"]
    Calendar["calendar.md"]
    Progress["progress-screen.md"]
    AppLimits["app-limits.md"]
    Notifications["notifications.md"]

    StartupConfig --> DataModel
    Pomodoro --> DataModel
    Calendar --> DataModel
    Progress --> DataModel
    AppLimits --> DataModel
    Progress -->|"AppRule writes"| AppLimits
    Pomodoro -->|"FocusFailNotifier"| Notifications
    AppLimits -->|"UsageLimitNotifier"| Notifications
    Calendar -->|"EventReminderReceiver"| Notifications
    Calendar -.->|"BootReceiver also re-arms"| AppLimits
```

Declared exclusions from the system docs (owned elsewhere):
`popups`/`helpers`/`feedback` (see [`architectural_patterns.md`](architectural_patterns.md)).

---

## Navigation graph

```mermaid
graph LR
    BottomNav["Bottom Navigation (top level)"]
    BottomNav --> Home["HomeFragment"]
    BottomNav --> Progress["ProgressFragment"]
    BottomNav --> CalMonth["CalendarFragmentMonth"]
    BottomNav --> Projects["ProjectsFragment"]
    BottomNav --> Blocking["BlockingFragment"]
    CalMonth -->|"toolbar switch"| CalWeek["CalendarFragmentWeek"]
    CalWeek  -->|"toolbar switch"| CalMonth
    Projects --> ProjectDetail["ProjectDetailFragment (projectId: int)"]
    Home --> Focus["FocusFragment"]
    Focus --> CycleComplete["CycleCompleteFragment"]
    Progress --> AllProgress["AllProgressFragment"]
    AllProgress --> AppDetail
    Blocking --> AppDetail["AppDetailFragment (packageName: string)"]
```

Destination ids (`res/navigation/mobile_navigation.xml`): top level `navigation_home`,
`navigation_progress`, `navigation_calendar_month`, `navigation_calendar_week`,
`navigation_projects`, `navigation_blocking`; secondary `navigation_project_detail` (global action
`action_global_project_detail`), `navigation_focus`, `navigation_cycle_complete`,
`navigation_all_progress`, `navigation_app_detail`. Entry points: Home's main
button, or a task row with a session running → Focus (finishing the cycle navigates to `navigation_cycle_complete`, popping Focus);
Progress "See all your progress" → All progress; an app in Bloqueo → App detail (`packageName`), whose
"Editar en Bloqueo" goes back to the tab with that row open; Projects card long-press or "Open project" →
project detail. Done in u13–u20; Back always returns to the previous screen.

**Chrome per destination (u12):** `MainActivity` hides `nav_view` + `nav_divider` from an
`addOnDestinationChangedListener` unless the destination is in `TOP_LEVEL_DESTINATIONS` (the 6
top-level ids above). Fragments never toggle the bottom nav themselves. Secondary screens get
their back arrow + title from `@layout/view_top_bar` (`MaterialToolbar` id `topBar`, style
`Widget.BBetter.Toolbar.Secondary`) bound with `ui/common/TopBarHelper.bind(fragment, view, title)`;
arrow and system back both pop to wherever you came from.

**Debug entry (debug builds only):** `SplashActivity` forwards its extras to `MainActivity`, which
handles `bb_debug_nav` = `focus|cycle_complete|all_progress|app_detail`, optional
`bb_debug_from` = `home|progress|calendar|projects|blocking` (tab opened first, so back lands there) and
`bb_debug_pkg` (for `app_detail`). See `bbetter-selectors.md`.

## Where the visual layers live (u24)

| Path | What |
|---|---|
| `ui/common/widget/` | Reusable compound views (`StatTileView`, `SectionHeaderView`, `SegmentedControlView`, `PeriodNavigatorView`, `LimitLineView`, `ProgressRowView`, `StreakWeekView`, `AvatarView`, `StepperView`, `EmptyStateView`) |
| `ui/common/chart/` | `ChartStyler` + rounded bar renderers (`RoundedBarChartRenderer`, `RoundedCombinedChartRenderer`, `BandBarDataSet`) |
| `ui/common/TopBarHelper`, `SingleEvent` | Secondary-screen top bar; single-use LiveData events |
| `ui/focus/`, `ui/projects/`, `ui/progress/`, `ui/blocking/`, `ui/screentime/` | Screens: Focus + Cycle complete, Projects + detail, Progress + All progress, Bloqueo + rule sheet, App detail |
| `social/` | Social mock behind `BuildConfig.FEATURE_SOCIAL_MOCK` (hidden in release) |
| `res/values/strings_<area>.xml`, `dimens_<area>.xml`, `styles_<area>.xml` | Per-screen resources (EN + `values-es`), see [`style_guide.md`](style_guide.md) §3b |
| `app/src/debug/` | `DebugGalleryActivity` (widget/chart gallery), debug-only |

Start destination: `SplashActivity` (real `LAUNCHER` activity) → `MainActivity` → `HomeFragment`.

---

## Known quirks and tech debt

- **`DBMigration` naming**: It is the `Application` class (registered in manifest as `android:name`) *and* holds Room migration objects. The name implies only the migrations.
- **`InitialConfiguration` is legacy**: extends `AppCompatActivity` but is instantiated as a singleton. Logic has moved to `SplashActivity`. See `startup-config.md`.
- **Single entity for all calendar entry types**: `CalendarEntry` represents events, tasks, and reminders via an int `type` field. See `calendar.md`.
- **Destructive migration is active**: any Room schema version bump without a real `Migration` wipes the database (CLAUDE.md rule #6). See `data-model.md` for the migration history (v6→v10) and the one gap (v8→v9) that already did this once.
- **`material` pinned to 1.9.0** — see [`app/build.gradle`](../../app/build.gradle:47).
- **Mixed-language comments**: Spanish, Catalan, and English coexist throughout. Don't normalize unless asked.
- **Two independent "over usage limit" computations** — see `app-limits.md`'s Invariants section.

See also: [`architectural_patterns.md`](architectural_patterns.md) for the per-pattern playbook, [`common_errors.md`](common_errors.md) for symptom→fix tables, and [`.claude/docs/systems/`](systems/) for per-subsystem detail.
