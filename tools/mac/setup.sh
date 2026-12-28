#!/bin/bash
# Installs what building and trying the app on a Mac needs. Safe to run again.
set -e
cd "$(dirname "$0")"
command -v brew > /dev/null || { echo "Install Homebrew first: https://brew.sh"; exit 1; }
brew list --versions openjdk@21 > /dev/null || brew install openjdk@21
source ./env.sh
mkdir -p "$ANDROID_HOME"
if [ ! -x "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" ]; then
  brew list --cask android-commandlinetools > /dev/null 2>&1 || brew install --cask android-commandlinetools
  "$(brew --prefix)/share/android-commandlinetools/cmdline-tools/latest/bin/sdkmanager" \
    --sdk_root="$ANDROID_HOME" "cmdline-tools;latest"
fi
echo "Android asks you to accept its licenses:"
sdkmanager --licenses
sdkmanager "platform-tools" "emulator"
case "$(uname -m)" in arm64) ABI=arm64-v8a ;; *) ABI=x86 ;; esac
# Older versions of sdkmanager write the names with ;, newer ones with /
IMAGE="$(sdkmanager --list 2> /dev/null | tr '/' ';' | grep -oE "system-images;android-3[1-6];android-tv;$ABI( |$)" | tr -d ' ' | sort -u | tail -1)"
FREE_GB="$(df -g "$ANDROID_HOME" | awk 'NR == 2 {print $4}')"
if [ -n "$IMAGE" ] && [ ! -d "$ANDROID_HOME/$(echo "$IMAGE" | tr ';' '/')" ] && [ "$FREE_GB" -lt 20 ]; then
  echo "The emulator needs about 20 GB of free space, there are $FREE_GB: it is left out. Free some and run this again"
elif [ -n "$IMAGE" ]; then
  sdkmanager "$IMAGE"
  avdmanager list avd -c | grep -qx "$AVD" || echo no | avdmanager create avd -n "$AVD" -k "$IMAGE" -d tv_1080p
else
  echo "No Android TV image for $ABI was found: the emulator is left out"
fi
echo "sdk.dir=$ANDROID_HOME" > "$ROOT/local.properties"
echo "Ready. Next: tools/mac/run.sh emulator   or   tools/mac/run.sh tv <address of the TV>"
