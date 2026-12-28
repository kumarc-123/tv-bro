#!/bin/bash
# The steps of steps.sh on the device of ANDROID_SERIAL; pictures and the log go to $OUT (see tools/mac/check.sh)
cd "$(dirname "$0")" || exit 1
PKG=com.logicruns.tvbrowser
N=0
key() { for k in "$@"; do adb shell input keyevent "$k"; sleep 0.7; done; }
shot() { N=$((N + 1)); adb exec-out screencap -p > "$OUT/$(printf %02d $N)-$1.png"; echo "$1"; }
open() {
  adb shell "am start -W -n $PKG/com.phlox.tvwebbrowser.activity.main.MainActivity -a android.intent.action.VIEW -d '$1'" > /dev/null
  sleep "${2:-9}"
}
adb logcat -c
(cd pages && exec python3 -m http.server 8099 > /dev/null 2>&1) &
SERVER=$!
trap 'kill $SERVER' EXIT
source ./steps.sh
adb logcat -d > "$OUT/log.txt"
grep -E "FATAL|AndroidRuntime" "$OUT/log.txt" | tail -40
