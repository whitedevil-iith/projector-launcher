#!/usr/bin/env bash
# Shows the launcher in an Android TV window on this computer. The projector is not involved.
set -e
sdk="${ANDROID_HOME:-$HOME/Android/Sdk}"
adb="$sdk/platform-tools/adb"; [ -x "$adb" ] || adb=adb
apk="$(dirname "$(readlink -f "$0")")/../app/build/outputs/apk/release/app-release.apk"
[ -f "$apk" ] || { echo "Build the app first, see README.md"; exit 1; }
dev=emulator-5580
log="${TMPDIR:-/tmp}/projector-preview.log"
if ! pgrep -f "avd projector .*-port 5580" >/dev/null; then
  setsid "$sdk/emulator/emulator" -avd projector -no-boot-anim -no-snapshot -port 5580 >"$log" 2>&1 </dev/null &
  sleep 3
fi
echo "Starting, about half a minute..."
for _ in $(seq 90); do
  [ "$("$adb" -s "$dev" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && ready=1 && break
  pgrep -f "avd projector .*-port 5580" >/dev/null || break
  sleep 1
done
[ -n "$ready" ] || { echo "The window did not start. Details: $log"; exit 1; }
"$adb" -s "$dev" install -r "$apk"
"$adb" -s "$dev" shell am start -n dev.glasshome/.HomeActivity
echo "Arrow keys move, Enter is OK, Esc is Back."
