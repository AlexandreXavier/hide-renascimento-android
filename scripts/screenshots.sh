#!/bin/sh
# The Google Play screenshots (issue #12): ScreenshotTest in each of the app's languages, on the device
# ANDROID_SERIAL names, with a clean status bar. The PNGs go to OUT/LANGUAGE/.
#
#   ANDROID_SERIAL=emulator-5554 scripts/screenshots.sh build/screenshots/phone
#
# It clears the app's data on that device first: run it on an emulator, never on a phone in use.
set -eu

out=${1:?usage: scripts/screenshots.sh OUT}
app=uk.hideapp.hide
runner=$app.test/androidx.test.runner.AndroidJUnitRunner

./gradlew -q :app:installDebug :app:installDebugAndroidTest

adb shell settings put global sysui_demo_allowed 1
demo() { adb shell am broadcast -a com.android.systemui.demo -e command "$@" > /dev/null; }
demo enter
demo clock -e hhmm 0941
demo battery -e level 100 -e plugged false
demo network -e wifi show -e level 4 -e mobile hide
demo notifications -e visible false

for language in en-GB es-ES pt-PT; do
    adb shell pm clear $app > /dev/null
    adb shell cmd locale set-app-locales $app --locales $language
    adb shell am instrument -w -e class $app.ScreenshotTest -e screenshotLanguage $language $runner | tee /dev/stderr | grep -q "^OK (1 test)"
    mkdir -p "$out/$language"
    adb pull /sdcard/Android/data/$app/files/screenshots/. "$out/$language/" > /dev/null
done

demo exit
adb shell cmd locale set-app-locales $app --locales ""
echo "screenshots in $out"
