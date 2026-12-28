---
name: verify
description: Prove that a change works in the running BBetter app, not only that it compiles. Use before committing a change to screens or runtime behaviour, or when the user says "/verify", "check that it works", "pruébalo en el emulador".
---

# verify

The goal is evidence that the changed behaviour works for a user, from a build of the current code.

1. `bash scripts/check.sh` passes. It covers compilation, unit tests, lint, design tokens and the harness scripts.
2. Give the [`ui-tester`](../../agents/ui-tester.md) subagent the flow to drive. It installs the build on a leased
   emulator and reads `logcat -b crash`, and it keeps the XML dumps out of this conversation. The brief says:
   - which screen changed and what a user should now see;
   - one case that should fail or do nothing (permission denied, empty list, back in the middle of the flow);
   - for state that must survive: rotation, process death, or a reboot for alarms.
3. When the change is visual, look at a capture yourself. The UI dump cannot see charts, colours or overlap.
4. A change under `firebase/` is verified with `bash firebase/scripts/run-tests.sh`.

The user's phone holds real data, so flows run on the emulator. Use the phone only when the user asks for it.

Report the steps driven, what was seen in each, and what was not verified and why.
