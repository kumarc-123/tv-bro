#!/bin/bash
# Runs the app on an Android TV emulator with the keys of a remote and prints what the screen shows (small pictures
# in base64: the log is all there is to read)
cd "$(dirname "$0")"
PKG=com.logicruns.tvbrowser
N=0
key() { for k in "$@"; do adb shell input keyevent "$k"; sleep 0.7; done; }
shot() {
  N=$((N + 1))
  adb exec-out screencap -p > /tmp/s.png
  convert /tmp/s.png -resize 800x -quality 55 /tmp/s.jpg
  echo "PIC-$(printf %02d $N)-$1-START"; base64 -w 0 /tmp/s.jpg; echo; echo "PIC-END"
}
open() { adb shell am start -W -n $PKG/com.phlox.tvwebbrowser.activity.main.MainActivity -a android.intent.action.VIEW -d "$1" > /dev/null; sleep "${2:-9}"; }
adb install -r ../../app/build/outputs/apk/genericGeckoExcluded/debug/*.apk
adb logcat -c
(cd pages && python3 -m http.server 8099 > /dev/null 2>&1) &
adb shell dumpsys webviewupdate | grep -i current
source ./steps.sh
adb logcat -d | grep -E "AndroidRuntime|FATAL|chromium.*CONSOLE|PageTargets|TargetNavigator" | tail -60
