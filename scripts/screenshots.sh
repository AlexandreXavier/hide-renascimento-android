#!/bin/sh
# The Google Play screenshots (issue #12): ScreenshotTest in each of the app's languages, on the device
# ANDROID_SERIAL names, with a clean status bar. The PNGs go to OUT/LANGUAGE/.
#
#   ANDROID_SERIAL=emulator-5554 scripts/screenshots.sh build/screenshots/phone
#
# LANGUAGES picks some of them, as in LANGUAGES="es-ES pt-PT".
#
# It clears the app's data on that device first: run it on an emulator, never on a phone in use.
set -eu

out=${1:?usage: scripts/screenshots.sh OUT}
app=uk.hideapp.hide
runner=$app.test/androidx.test.runner.AndroidJUnitRunner

# A release build, signed with another key, would refuse the debug build over it.
adb uninstall $app > /dev/null 2>&1 || true
adb uninstall $app.test > /dev/null 2>&1 || true
./gradlew -q :app:installDebug :app:installDebugAndroidTest

# On a slow emulator a «not responding» dialog of the launcher or System UI takes the focus the
# test needs to paste: hide those dialogs while it runs.
errors=$(adb shell settings get global hide_error_dialogs | tr -d '\r')
adb shell settings put global hide_error_dialogs 1
adb shell input keyevent KEYCODE_HOME
adb shell settings put global sysui_demo_allowed 1
demo() { adb shell am broadcast -a com.android.systemui.demo -e command "$@" > /dev/null; }
demo enter
demo clock -e hhmm 0941
demo battery -e level 100 -e plugged false
demo network -e wifi show -e level 4 -e mobile hide
demo notifications -e visible false

shoot() {
    adb shell pm clear $app > /dev/null
    adb shell cmd locale set-app-locales $app --locales "$1"
    adb shell am instrument -w -e class $app.ScreenshotTest -e screenshotLanguage "$1" $runner | tee /dev/stderr | grep -q "^OK (1 test)"
}

for language in ${LANGUAGES:-en-GB es-ES pt-PT}; do
    # A slow emulator can be stopped for not starting the app in time: try again before giving up.
    shoot $language || shoot $language || shoot $language
    mkdir -p "$out/$language"
    adb pull /sdcard/Android/data/$app/files/screenshots/. "$out/$language/" > /dev/null
done

demo exit
adb shell cmd locale set-app-locales $app --locales ""
if [ "$errors" = null ]; then adb shell settings delete global hide_error_dialogs > /dev/null; else adb shell settings put global hide_error_dialogs "$errors"; fi
echo "screenshots in $out"
