# Review instructions

BBetterCalendar has one developer and no pull requests: a review reads the branch, or what `main` has that
`origin/main` does not. The repository is public.

## Important here

Report these as Important, with the `file:line` that proves the claim:

- **User data is lost or wrong.** A Room `@Database(version)` bump without a real `Migration` (the destructive fallback
  empties every table), a repeating series edited or deleted beyond the chosen day, a phone-calendar event changed or
  deleted without the user asking.
- **A session, limit or reminder silently fails.** The Pomodoro after process death or in the background, an alarm not
  re-armed after a reboot, a block that does not appear or cannot be left.
- **Someone sees another user's data.** Firestore or RTDB rules, Functions, blocked users, presence, and anything that
  would let a debug build reach the real Firebase project.
- **Crashes and main-thread work.** Room or disk on the main thread, `setValue` from a background thread, a fragment view
  used after `onDestroyView`.
- **A secret or personal data in a commit.** Keystores, tokens, real names or emails in fixtures or captures.

## How to report

- If the bug belongs to a pattern, search for the other cases and list them in the same finding.
- When the change touches the timer, repeating events or migrations, read the Invariants section of the matching
  `.claude/docs/systems/*.md` and check each one.
- Style, naming and wording are nits: at most five, in one list at the end.
- In a second round, review only what changed since the first.

## Skip

- `app/src/main/java/com/example/bbettercalendar/ui/calendar/weekview/` (vendored), `app/schemas/`, lockfiles, and the
  vendored design skills in `.claude/skills/`.
- Design tokens, lint, compilation and unit tests: `scripts/check.sh` covers them.
- Comments in Spanish, Catalan or English: the mix is intended.
