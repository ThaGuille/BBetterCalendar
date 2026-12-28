#!/usr/bin/env bash
# Checks a change must pass. CI runs the same script (.github/workflows/ci.yml).
#   bash scripts/check.sh           build, unit tests, lint, design tokens, harness script tests
#   bash scripts/check.sh --quick   the same without Gradle (seconds)
# The Firebase suite is separate: bash firebase/scripts/run-tests.sh
# Every check runs even when one fails. Exit 0 = all passed, 1 = the listed ones failed, 2 = usage.
set -u
cd "$(dirname "${BASH_SOURCE[0]}")/.." || exit 2

quick=0
case "${1:-}" in
  '') ;;
  --quick) quick=1 ;;
  *) sed -n '2,6p' "$0"; exit 2 ;;
esac

py=python3; gradle=./gradlew
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) py=python; gradle=./gradlew.bat ;; esac   # there python3 is another interpreter
logs="$(mktemp -d)"; trap 'rm -rf "$logs"' EXIT
names=(); pids=()
run() { local name="$1"; shift; "$@" >"$logs/$name" 2>&1 & names+=("$name"); pids+=($!); }

run design-tokens "$py" .claude/scripts/token_audit.py --baseline .claude/scripts/token_audit_baseline.json
for t in .claude/scripts/test/test_*.py; do
  # The emulator-lease test waits on real timeouts for minutes: always in CI, here only when its scripts changed.
  if [ "$t" = .claude/scripts/test/test_with_emulator.py ] && [ -z "${CI:-}" ] &&
     git diff --quiet origin/main -- .claude/scripts .claude/skills/adb-ui-test/scripts 2>/dev/null; then
    echo "skip  test_with_emulator (its scripts did not change; CI runs it)"; continue
  fi
  run "$(basename "$t" .py)" "$py" "$t"
done
[ "$quick" = 1 ] || run gradle "$gradle" assembleDebug testDebugUnitTest lintDebug --continue

failed=()
for i in "${!pids[@]}"; do
  if wait "${pids[$i]}"; then echo "ok    ${names[$i]}"; else
    failed+=("${names[$i]}"); echo "FAIL  ${names[$i]}"; tail -40 "$logs/${names[$i]}" | sed 's/^/      /'
  fi
done
if [ ${#failed[@]} -gt 0 ]; then echo "check: failed: ${failed[*]}"; exit 1; fi
echo "check: all passed"
