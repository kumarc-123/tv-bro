#!/bin/bash
# Builds the app and starts it:  run.sh emulator  |  run.sh tv [address of the TV]
set -e
source "$(dirname "$0")/env.sh"
case "$1" in
  emulator)
    export ANDROID_SERIAL=emulator-5554
    if ! adb devices | grep -q "^$ANDROID_SERIAL"; then
      nohup emulator -avd "$AVD" -port 5554 -no-snapshot-save > /tmp/nodi-emulator.log 2>&1 &
      adb wait-for-device
      until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done
    fi ;;
  tv)
    if [ -n "$2" ]; then
      case "$2" in *:*) TV="$2" ;; *) TV="$2:5555" ;; esac
      adb connect "$TV"
    else
      TV="$(adb devices | awk '$2 == "device" && $1 !~ /^emulator/ {print $1; exit}')"
      [ -n "$TV" ] || { echo "No TV is connected: run.sh tv <address of the TV>"; exit 1; }
    fi
    export ANDROID_SERIAL="$TV" ;;
  *) echo "run.sh emulator  |  run.sh tv [address of the TV]"; exit 1 ;;
esac
(cd "$ROOT" && ./gradlew assembleGenericGeckoExcludedDebug -PdebugNotDebuggable)
if ! OUT="$(adb install -r "$APK" 2>&1)"; then
  echo "$OUT"
  case "$OUT" in *INSTALL_FAILED_UPDATE_INCOMPATIBLE*)
    echo "The app there was built on another computer. Remove it once (its tabs, history and bookmarks go with it):"
    echo "  adb -s $ANDROID_SERIAL uninstall $PKG" ;;
  esac
  exit 1
fi
adb shell monkey -p "$PKG" -c android.intent.category.LEANBACK_LAUNCHER 1 > /dev/null
echo "Started on $ANDROID_SERIAL"
