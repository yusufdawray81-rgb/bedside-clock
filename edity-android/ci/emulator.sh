#!/usr/bin/env bash
# Boots an Android emulator, runs the real edit on it, and brings back the video and screenshots.
set -uo pipefail
out=$1; mkdir -p "$out"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
image="system-images;android-34;google_apis;x86_64"
yes | sdkmanager "$image" emulator platform-tools > /dev/null
echo no | avdmanager create avd -n edity -k "$image" -d pixel_6 --force
emulator -avd edity -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 6144 -cores 4 -partition-size 8192 > "$out/emulator.log" 2>&1 &
timeout 300 adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done' || exit 1
adb shell settings put global window_animation_scale 0
adb install -r -g app/build/outputs/apk/debug/app-debug.apk || exit 1
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
adb shell mkdir -p /data/local/tmp/edity
adb push "$FIXTURES/raw.mp4" "$FIXTURES/reference.mp4" /data/local/tmp/edity/
adb shell chmod -R a+rX /data/local/tmp/edity
adb logcat -c
timeout 1500 adb shell am instrument -w com.dawray.edity.app.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/tests.txt"
adb pull /sdcard/Android/data/com.dawray.edity.app/files "$out/" || true

# The app itself: open it, look at each tab, then open the edit that was just made.
shot() { sleep "$2"; adb exec-out screencap -p > "$out/$1.png"; }
adb shell am start -W -n com.dawray.edity.app/com.dawray.edity.MainActivity
shot app-1-first 8
tap() { # taps the first thing whose text or description matches
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  read -r x y < <(adb shell cat /sdcard/ui.xml | python3 -c '
import re,sys
for m in re.finditer(r"<node[^>]*>", sys.stdin.read()):
    n=m.group(0)
    if re.search(r"(text|content-desc)=\"[^\"]*"+sys.argv[1], n):
        a=list(map(int,re.findall(r"\d+", re.search(r"bounds=\"([^\"]*)", n).group(1))))
        print((a[0]+a[2])//2,(a[1]+a[3])//2); break' "$1")
  [ -n "${x:-}" ] && adb shell input tap "$x" "$y"
}
tap "Start editing"; shot app-2-home 4
tap "AI editing"; shot app-3-ai 4
tap "Normal editing"; shot app-4-normal 4
tap "Carry on with"; shot app-5-editor 10
tap "Captions"; shot app-6-captions 4
adb logcat -d > "$out/logcat.txt"
grep -E "FATAL EXCEPTION|ANR in com.dawray" "$out/logcat.txt" && exit 1
grep -q "^OK (" "$out/tests.txt"
