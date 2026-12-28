#!/bin/bash
# Presses the keys of a remote on the emulator and saves what the screen shows after each. Start it after run.sh emulator
source "$(dirname "$0")/env.sh"
export ANDROID_SERIAL=emulator-5554 OUT="$ROOT/build/tv-check"
rm -rf "$OUT"; mkdir -p "$OUT"
bash "$ROOT/tools/tv-check/check.sh"
echo "Pictures: $OUT"
