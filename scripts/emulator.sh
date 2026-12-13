#!/bin/sh
# Starts the Android 16 emulator used for HIDE's instrumented tests and
# waits until it has booted. The AVD and its temporary data live on the
# external disk, so nothing large lands on the startup disk.
#
#   scripts/emulator.sh            start hide-api36 with a window
#   scripts/emulator.sh -no-window start it headless
#
# Override the place or the AVD with ANDROID_AVD_HOME and HIDE_AVD.
set -eu

ANDROID_AVD_HOME=${ANDROID_AVD_HOME:-/Volumes/Vouga/HIDE-android-avd}
AVD=${HIDE_AVD:-hide-api36}
SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}
export ANDROID_AVD_HOME

if [ ! -f "$ANDROID_AVD_HOME/$AVD.ini" ]; then
  echo "No AVD $AVD in $ANDROID_AVD_HOME." >&2
  exit 1
fi

# The AVD keeps its data partition in a temporary file: keep it beside the AVD.
TMPDIR="$ANDROID_AVD_HOME/tmp"
mkdir -p "$TMPDIR"
export TMPDIR

adb="$SDK/platform-tools/adb"
log="$TMPDIR/$AVD.log"
"$SDK/emulator/emulator" -avd "$AVD" -no-snapshot -no-boot-anim "$@" >"$log" 2>&1 &
echo "Emulator $AVD started (pid $!, log $log)."

"$adb" -e wait-for-device
until [ "$("$adb" -e shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do
  sleep 2
done
echo "Emulator $AVD has booted."
