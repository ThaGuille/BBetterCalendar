#!/usr/bin/env bash
# Rebuilds bb_ui_server.jar (committed: the machines that only run walks need no javac or d8).
#   bash build.sh        needs javac on PATH and the SDK in $ANDROID_HOME, %LOCALAPPDATA%/Android/Sdk or ~/Android/Sdk
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:-}"; [ -d "$sdk" ] || sdk="${LOCALAPPDATA:-}/Android/Sdk"; [ -d "$sdk" ] || sdk="$HOME/Android/Sdk"
jar="$sdk/platforms/android-36/android.jar"
tools=$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
# android.jar leaves the hidden DisplayManagerGlobal out: a stub is enough to compile, the device has the real one.
mkdir -p "$tmp/stub/android/hardware/display" "$tmp/stubs" "$tmp/out"
cat > "$tmp/stub/android/hardware/display/DisplayManagerGlobal.java" <<'J'
package android.hardware.display;
public final class DisplayManagerGlobal {
    public static DisplayManagerGlobal getInstance() { return null; }
    public android.view.Display getRealDisplay(int id) { return null; }
}
J
sep=:; case "$(uname -s)" in MINGW*|MSYS*) sep=';';; esac
w() { if command -v cygpath >/dev/null; then cygpath -m "$1"; else echo "$1"; fi; }
javac -nowarn -source 8 -target 8 -cp "$(w "$jar")" -d "$(w "$tmp/stubs")" "$(w "$tmp/stub/android/hardware/display/DisplayManagerGlobal.java")" 2>/dev/null
javac -nowarn -source 8 -target 8 -cp "$(w "$jar")$sep$(w "$tmp/stubs")" -d "$(w "$tmp/out")" UiServer.java 2>&1 | grep -v "^warning\|^[0-9]* warning\|^Note" || true
java -cp "$(w "$tools/lib/d8.jar")" com.android.tools.r8.D8 --min-api 24 --lib "$(w "$jar")" --output "$(w "$tmp/bb.jar")" "$(w "$tmp/out/UiServer.class")"
cp "$tmp/bb.jar" bb_ui_server.jar
ls -l bb_ui_server.jar
