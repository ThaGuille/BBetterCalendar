# CLAUDE.md

BBetterCalendar is an Android app (Java, Views, MVVM + Hilt + Room): Pomodoro timer, habit streaks, calendar and
projects, app limits and friends. It has one developer. The GitHub repository is **public**, so anything committed can be
read by anyone.

This file holds what the code does not show. Versions are in `app/build.gradle`; the package map is in
[`architecture.md`](.claude/docs/architecture.md).

## Rules

Other files cite these by number, so keep the numbers.

1. **Plans live in `.claude/plans/<kebab-slug>.md`**, so that they outlive the conversation and reach the other machine.
   The [`save-plan`](.claude/skills/save-plan/SKILL.md) skill has the template. Update the status line of an old plan
   instead of deleting it.
2. **New UI uses the `bb_*` colours and `TextAppearance.BBetter.*`**, because dark mode and the palette hang from those
   tokens. The old palette (`azul`, `verde`, `purple_500`, `white`…) was deleted. Each screen keeps its resources in
   `strings_<area>.xml` (with its `values-es` twin), `dimens_<area>.xml` and `styles_<area>.xml`. Details:
   [`style_guide.md`](.claude/docs/style_guide.md).
3. **Room and disk work runs on an `ExecutorService`**, and background code updates LiveData with `postValue`, because
   `setValue` throws off the main thread. Fragments observe with `getViewLifecycleOwner()`, or a returning screen gets
   duplicate observers.
4. **Build `CalendarEntry` with `CalendarEntry.EventBuilder` and `.build()`**, which fills in the defaults and the
   derived times that direct field assignment leaves empty.
5. **Leave the language of comments as it is.** The mix of Spanish, Catalan and English is intended.
6. **A new `@Database(version)` needs a real `Migration`.** `AppDatabase` falls back to a destructive migration, so
   without one the update empties the user's database. Recipe: [`workflows.md`](.claude/docs/workflows.md) §7.
7. **See a large UI or runtime change working on the emulator before calling it done**; many bugs here compile and pass
   the unit tests. The [`verify`](.claude/skills/verify/SKILL.md) skill says how, and it delegates to the `ui-tester`
   subagent to keep UI dumps out of the conversation. The user has authorised launching that subagent for this. A Stop
   hook reminds you once when the uncommitted diff is large and an emulator is attached.
8. **Finished work goes straight to `main`, pushed, without asking.** Commit it, bring it into `main` (fast-forward when
   possible; there are no pull requests) and `git push origin main`, then say in one line what was pushed. This is the
   user's standing authorization to commit, merge and push. Hold the push, and say why, only when an important decision is
   still the user's; a check failed or could not run, or a bug you found is still open; or something is left for the user
   to review or try before it ships. If the push gate asks for a review, run it, fix what it finds and push. Stage only
   the files of your own task, because other chats may have uncommitted work in the same tree. Never force-push `main`.

## Done means

`bash scripts/check.sh` passes (build, unit tests, lint, design tokens, harness scripts; CI runs the same), rule 7 is met
when it applies, and the system doc of the area matches the new behaviour. A change under `firebase/` also passes
`bash firebase/scripts/run-tests.sh`.

## Things you would not guess

- The `applicationId` is `io.github.thaguille.bbettercalendar`; the code package is `com.example.bbettercalendar`.
  `adb` and `am start` need the first, and it can never change because of Play.
- `com.google.android.material` stays at 1.9.0 and `appcompat` at 1.6.1: `app/build.gradle` warns that upgrading breaks the app.
- The phone the user connects holds their real data. Test on the emulator; use the phone only when asked.
- Debug builds talk to the Firebase Emulator Suite. `-PfirebaseEmulator=false` would create real users, and deploying to
  Firebase is the user's step ([`firebase/DEPLOY.md`](firebase/DEPLOY.md)).
- Several sessions often work at once. If the checkout has changes you did not make, leave them alone and work in a
  `git worktree` (copy `local.properties` into it).

## Two machines

| | Windows 11 | Linux (Ubuntu) |
|---|---|---|
| Shell | Git Bash preferred; PowerShell is 5.1 (no `&&`) | bash |
| Gradle | `./gradlew.bat <task>` | `./gradlew <task>` |
| adb | on PATH | `python3 .claude/skills/adb-ui-test/scripts/bbadb.py adb <args>` |
| Emulator | `python .claude/scripts/with-emulator.py [--install] -- "<cmd>"` | the same with `python3` |

`with-emulator.py` leases a free emulator, so parallel sessions do not collide. Most hooks and adb scripts have a
Windows version (`.ps1`) and a Linux twin (`.sh` or `.py`): change both.

## Where the knowledge is

Read the system doc before changing its area: it holds the invariants. When a doc and the code disagree, the code is
right; fix the doc and its `Last verified:` date.

- `.claude/docs/systems/`: [`data-model`](.claude/docs/systems/data-model.md),
  [`pomodoro-timer`](.claude/docs/systems/pomodoro-timer.md), [`calendar`](.claude/docs/systems/calendar.md) (phone
  calendar included), [`projects`](.claude/docs/systems/projects.md),
  [`app-limits`](.claude/docs/systems/app-limits.md) (the Bloqueo tab),
  [`progress-screen`](.claude/docs/systems/progress-screen.md),
  [`notifications`](.claude/docs/systems/notifications.md), [`startup-config`](.claude/docs/systems/startup-config.md),
  [`social`](.claude/docs/systems/social.md), [`welcome`](.claude/docs/systems/welcome.md) (new installs and permission
  explanations), [`ui-placeholders`](.claude/docs/systems/ui-placeholders.md) (UI that
  still shows mock data).
- `.claude/docs/`: [`architectural_patterns`](.claude/docs/architectural_patterns.md),
  [`workflows`](.claude/docs/workflows.md) (add a popup, entity, screen, colour or migration),
  [`common_errors`](.claude/docs/common_errors.md) (symptom → fix), [`harness`](.claude/docs/harness.md) (this Claude
  setup).
- [`PRODUCT.md`](PRODUCT.md): who the app is for, its positioning, tone and brand criteria. Read it before work on
  marketing, videos, the icon, the name or UI copy.
- What is left to do in the app, and how far each item can go without the user:
  [`pendientes.md`](.claude/plans/pendientes.md).
- The social system starts at its board, [`sistema-social.md`](.claude/plans/sistema-social.md); decisions are in
  `docs/social/`.
- Design work goes through the `impeccable` skill. The other design skills are vendored with local edits:
  [`skills/README.md`](.claude/skills/README.md) says which one to use, and updating them from upstream loses the edits.
