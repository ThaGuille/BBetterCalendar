# System — Welcome and first days (`welcome/`, `ui/welcome/`, `ui/permissions/`)

**Last verified:** 2026-12-28 · Code wins on conflict — if you find drift, fix this doc and bump the date.

What a new install sees: a cover and five steps that set the app up, a real first session in the normal Focus screen, the
account offer, the next session planned, and «First steps» on Home for a week. It also owns the full-screen permission
explanations and the permission rows. The reasons (research, decisions) are in
[`bienvenida-y-primeros-dias.md`](../../plans/bienvenida-y-primeros-dias.md); what the user changed after trying the
prototype, in [`bienvenida-f2-implementacion.md`](../../plans/bienvenida-f2-implementacion.md).

## Files
| Class | Path | Role |
|---|---|---|
| `WelcomePrefs` | `welcome/` | SharedPreferences `welcome`: step, answers, first session and what was already offered. No Room column (rule 6). `getChanges()` drives the Home card |
| `WelcomeSteps`, `WelcomeGoal`, `SessionTimes`, `FollowUp`, `FirstSteps`, `DistractingApps` | `welcome/` | Pure rules, one JUnit each: order and restore of the steps, next occurrence of an hour, what comes after the session, items of the card, candidate apps for the first limit |
| `WelcomeSetup` | `welcome/` | Leaves things really done: task or project + task, 30-minute daily limit, the appointment. Called on the main thread, answers on it |
| `WelcomeFollowUp` | `welcome/` | `FollowUp` with what this install knows (accounts in this build, signed in or not) and the jump to the offer |
| `WelcomeFragment` / `WelcomeViewModel` | `ui/welcome/` | The steps. Modes: `SETUP` (new install, saves the step), `REPLAY` («See the welcome again» in «Notifications and permissions», and the goal row of «First steps») and `SESSION` (only the last step, from «First steps») |
| `AccountOfferFragment` | `ui/welcome/` | Google, email or «Not now». Offered once |
| `PlanNextSheet` | `ui/welcome/` | «Day 1 of N» and when the next session is |
| `FirstStepsCard` / `FirstStepsViewModel` | `ui/welcome/` | The card on Home (`card_first_steps.xml`) |
| `PermissionDisclosureDialog` | `ui/permissions/` | Base of `UsageDisclosureDialog` and `AccessibilityDisclosureDialog`: full screen, what it sees, what it does not, the taps to follow, and on return «It works» or «Not on yet» |
| `PermissionRows` | `ui/permissions/` | Rows with «Allow» / «On», used by the welcome and by «Notifications and permissions» |
| `NotificationPermissionRequest` | `ui/permissions/` | Android's notification dialog from a row, with the way out to Settings when Android no longer shows it |
| `AdvancedProtection` | `blocking/` | Android's Advanced Protection does not let this app use accessibility: say so instead of sending the user to Settings |

## Flow
1. `SplashActivity.initializeStats()`: no `Stats` row means a new install → `WelcomePrefs.markFreshInstall()`. Whoever
   updates already has the row and never sees any of this.
2. `MainActivity.openWelcomeIfPending()` opens `navigation_welcome` over Home, unless a notification (task, focus,
   project, inbox) opened the app; then it waits for the next launch. A friend's link does open it, with its own cover.
3. With an invitation waiting, the cover says so and offers the account first. Cover → goal → days a week
   (`WeeklyGoalStore`) → hour and notice → permissions → start. The step is saved, so closing the app resumes there. Back
   goes one step back; «Skip» and «Later» finish the welcome.
4. «Start now» creates the task and calls `startTaskFocus`: it is the ordinary Focus screen, with nothing added. The goal
   «use my phone less» creates a limit and opens the Blocking tab instead.
5. The session ends, **completed or cut**: account offer first (`FollowUp.ACCOUNT`), then, only if it was completed,
   `PlanNextSheet`. From «Cycle complete» the offer opens on leaving; from Focus, `MainActivity.showFollowUpIfFree()`.
6. «First steps» on Home until everything is done, it is closed, or 7 days pass.

## Invariants & gotchas
- **Planning the next session is locked until the first one is completed** (`FollowUp`, and `FirstSteps.Item.locked`).
- **A notice the user asked for is kept.** «Notify me at 18:00» books the task at that moment (`WelcomeSetup.bookNotice`), so
  closing the app, skipping, leaving it for later or cutting the session cannot lose it. «Start now» reuses that task when it
  is for today and keeps its time; one for tomorrow that still has the default title takes what was just chosen.
  `WelcomePrefs` remembers id **and** time: a task the user moved, finished or deleted is no longer the appointment, and is
  not touched.
- **A repeating task is never reused** (`WelcomeSetup.pending`): saving a draft without its repetition deletes the series.
- **The session can end with no activity alive**, so `MainActivity` compares with `WelcomePrefs.isSessionRunning()` on start.
- **Existing limits are never loosened**: `LimitRulesRepository.startDailyLimit` only switches on a rule that already exists.
- **Lengths are 10, 15 and 20 minutes**: longer than the default 20-minute timer would split into two blocks.
- **The button bar ignores taps for 400 ms after a step changes**: every step has its main button in the same place, so a
  double tap would answer the next question.
- **The permission list is not the accessibility disclosure.** Play wants that one alone, right before the request and
  with an affirmative tap: «Allow» opens it full screen, and consent is recorded there (`ConsentRecord`), never in the list.
- **Permission state is read from the system every time**, never remembered: a restored backup brings preferences without
  permissions. For the same reason `markFreshInstall()` clears the file.
- **`UsageAccess` and `AccessibilityAccess` open Settings with `CLEAR_TASK`**: with an old Settings screen underneath,
  Back would land there and not in BBetter.
- **The welcome counts as one offer of the notification permission**, however many times it is seen (`countNoticeAsk`). Planning a session is
  an explicit request (`AskReason.NEXT_SESSION`): it skips the 7/14-day wait, not the maximum of 3.
- **The `@phone` rule always exists, switched off**: `FirstStepsViewModel` counts a limit only if it is enabled or belongs
  to an app.
- **With accounts off (`FEATURE_SOCIAL = false`, release today) there is no account offer**, no «I have an account», and
  the last first step is the calendar instead of friends. `AccountRepository` is `Lazy` so that Firebase is not touched.
- **UI walks skip the welcome**: `START` adds `--ez bb_skip_welcome true` (debug only) unless the step says otherwise.

## Contracts
- Writes: `CalendarEntry`, `Project` (through their repositories), `limit_rule` (`LimitRulesRepository.startDailyLimit`),
  `WeeklyGoalStore`. Shared with: `notifications.md` (`PermissionGate`, task-start notice),
  `app-limits.md`, `social.md` (`JoinMethod`), `pomodoro-timer.md` (`FocusSessionEventPresenter`, Cycle complete).
- Not verifiable on the emulator: each manufacturer's accessibility warning and real Google sign-in.

## History

| Date | Change | Ref |
|---|---|---|
| 2026-12-28 | Created: welcome, account after the first session, first steps, full-screen permission explanations | `bienvenida-f2-implementacion.md` |
