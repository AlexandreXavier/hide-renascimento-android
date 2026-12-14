#!/bin/sh
# Checks what an APK promises (ADR-0006 and issue #2): no permission of the
# system but storage on Android 8 and 9, where saving to the gallery needs it
# (issue #4), and the camera, for «Ler QR» (issue #7), so no INTERNET
# (androidx.core's own signature permission, named after the app, is
# allowed); minSdk 26 and targetSdk 36; native code only for arm64-v8a and
# x86_64.
#
#   scripts/check-apk.sh [app/build/outputs/apk/debug/app-debug.apk]
set -eu

apk=${1:-app/build/outputs/apk/debug/app-debug.apk}
SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}
aapt2=$(ls -d "$SDK"/build-tools/*/aapt2 | sort -V | tail -1)
failed=0

permissions=$("$aapt2" dump permissions "$apk" | grep 'uses-permission' |
  grep -v "name='uk.hideapp.hide.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'" |
  grep -v "^uses-permission: name='android.permission.WRITE_EXTERNAL_STORAGE' maxSdkVersion='28'\$" |
  grep -v "^uses-permission: name='android.permission.CAMERA'\$" || true)
if [ -n "$permissions" ]; then
  echo "The APK asks for permissions:" >&2
  echo "$permissions" >&2
  failed=1
fi

badging=$("$aapt2" dump badging "$apk")
echo "$badging" | grep -q "^minSdkVersion:'26'" || { echo "minSdkVersion is not 26." >&2; failed=1; }
echo "$badging" | grep -q "^targetSdkVersion:'36'" || { echo "targetSdkVersion is not 36." >&2; failed=1; }

abis=$(unzip -Z1 "$apk" 'lib/*' | cut -d/ -f2 | sort -u | tr '\n' ' ')
if [ "$abis" != "arm64-v8a x86_64 " ]; then
  echo "The APK carries native code for: $abis(expected arm64-v8a x86_64)." >&2
  failed=1
fi

[ "$failed" = 0 ] && echo "$apk: no system permissions but storage up to Android 9 and the camera, minSdk 26, targetSdk 36, ABIs $abis"
exit "$failed"
