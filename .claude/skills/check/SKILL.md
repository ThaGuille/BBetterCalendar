---
name: check
description: Verify that the current changes build and pass the unit tests, lint and design-token checks. Use when the user says "/check" or "verify my changes build", and before committing code.
---

# check

Run `bash scripts/check.sh`. It is what CI runs: `assembleDebug`, `testDebugUnitTest`, `lintDebug`, the design-token
audit and the harness script tests, all at the same time. A cold build takes about three minutes, so run it in the
background.

- `bash scripts/check.sh --quick` skips Gradle, for changes to docs, resources or harness scripts.
- For one Gradle task while iterating, or when Gradle hangs, see [`bb-build`](../bb-build/SKILL.md).
- It does not cover Firebase (`bash firebase/scripts/run-tests.sh`) nor the running app ([`verify`](../verify/SKILL.md)).

Report pass or fail with the lines that explain a failure, not the whole output.
