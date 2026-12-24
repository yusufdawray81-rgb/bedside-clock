#!/usr/bin/env bash
# Boots an Android emulator, runs the real edit on it, and brings back the video and screenshots.
set -uo pipefail
out=$1; mkdir -p "$out"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
export ANDROID_AVD_HOME="$HOME/avd"; mkdir -p "$ANDROID_AVD_HOME"
image="system-images;android-${API:-34};google_apis;x86_64"
yes | sdkmanager "$image" emulator platform-tools > /dev/null
echo no | avdmanager create avd -n edity -k "$image" -d pixel_6 --force
ulimit -c unlimited; sudo sysctl -w kernel.core_pattern=/tmp/core.%e.%p
emulator -avd edity -no-window -no-audio -no-boot-anim -no-snapshot -gpu ${GPU:-swiftshader_indirect} -memory 6144 -cores 4 > "$out/emulator.log" 2>&1 &
emulator=$!
sleep 15; cat "$out/emulator.log"
timeout 400 adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done' || { cat "$out/emulator.log"; exit 1; }
adb shell settings put global window_animation_scale 0
adb install -r -g app/build/outputs/apk/debug/app-debug.apk || exit 1
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
adb shell mkdir -p /data/local/tmp/edity
adb push "$FIXTURES/raw.mp4" "$FIXTURES/reference.mp4" /data/local/tmp/edity/
adb shell chmod -R a+rX /data/local/tmp/edity
adb logcat -c
[ -n "${QUICK:-}" ] || timeout 2100 adb shell am instrument -w com.dawray.edity.app.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/tests.txt"
adb pull /sdcard/Android/data/com.dawray.edity.app/files "$out/" || true

# From here on nothing may hang, and when the virtual phone itself dies the log says so at once.
adb() { timeout 90 "$(type -P adb)" "$@"; }
set -x
# The app itself: open it, look at each tab, then open the edit that was just made.
alive() { kill -0 "$emulator" 2> /dev/null || { echo "THE VIRTUAL PHONE DIED before $1"; tail -20 "$out/emulator.log"; dump; exit 1; }; }
dump() { sleep 20; ls -la /tmp/core.*; sudo apt-get install -yq gdb > /dev/null 2>&1; c=$(ls -S /tmp/core.* | head -1); q=$(ls $ANDROID_HOME/emulator/qemu/linux-x86_64/qemu-system-x86_64-headless); timeout 300 gdb -batch -ex bt -ex "info registers rip" -ex "x/6i \$rip" "$q" "$c" 2>&1 | grep -v "^\[New\|warning" | tail -60 | cut -c1-250; }
shot() { sleep "$2"; alive "$1"; adb exec-out screencap -p > "$out/$1.png"; }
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
# The app closing by itself, in Kotlin or in native code. Prints why.
crashed() { adb logcat -b crash -d > "$out/crash.txt"; grep -E "com.dawray|awray.edity" "$out/crash.txt" > /dev/null || return 1; echo "CRASHED"; head -c 9000 "$out/crash.txt"; }
tap "Start editing"; shot app-2-home 4
if [ -n "${QUICK:-}" ]; then
  . ci/pick.sh; adb logcat -d > "$out/logcat.txt"
  echo "PICTURE pick"; base64 -w 0 "$out/pick.jpg"; echo; echo END
  grep -E -A25 "FATAL EXCEPTION|ANR in com.dawray" "$out/logcat.txt" | head -80; crashed && exit 1; exit 0
fi
tap "AI editing"; shot app-3-ai 4
tap "Normal editing"; shot app-4-normal 4
tap "Carry on with"; sleep 8; tap "Play"; shot app-5-editor 3; tap "Pause"
tap 'Captions"'; shot app-6-captions 4
tap "Done"; sleep 2
# The quick check: the edit as a page to read. Cut a word, put it back, and look at what a photo offers.
for _ in 1 2 3 4 5; do
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb shell cat /sdcard/ui.xml | grep -q 'Quick check"' && break
  adb shell input swipe 900 2270 300 2270 300; sleep 1
done
tap 'Quick check"'; shot check-1-page 4
tap 'three"'; shot check-2-word 2; tap "Cut it"; shot check-3-cut 3; tap "Undo"; sleep 2
tap "Photo 1,"; shot check-4-photo 2; tap "Done with this"; sleep 1; tap "Play"; shot check-5-playing 3; tap "Pause"
adb shell input swipe 500 1700 500 700 300; shot check-6-more 2
tap "Edit more"; sleep 2; adb shell input swipe 200 2270 1000 2270 200; adb shell input swipe 200 2270 1000 2270 200; sleep 1
# The web photos, the way a person would use them.
tap 'Photos"'; shot edit-1-photos 3
tap "reading book"; shot edit-2-search 14
adb shell input keyevent BACK; sleep 2
tap "[0-9] photos?\""; shot edit-3-picked 3
tap "Swap"; shot edit-4-swap 14
adb shell input keyevent BACK; sleep 2; tap "Delete one"; shot edit-5-deleted 2
tap "Undo"; sleep 1; tap "Done"; sleep 1; tap 'Title"'; shot edit-6-title 3
tap "Done"; sleep 2
tap "Clip 5,"; sleep 1; tap "Speed"; sleep 2; tap "1.5"; shot edit-8-speed 2; tap 'Done"'; shot edit-9-fast 3; tap "Undo"; sleep 1; tap 'Done"'; sleep 1
tap "Export"; sleep 3; tap "Export video"; shot app-7-exporting 5
# Leaving in the middle: the export carries on, with its progress in the notifications.
adb shell input keyevent HOME; sleep 3; adb shell cmd statusbar expand-notifications; shot edit-7-away 4
adb shell cmd statusbar collapse; sleep 1; adb shell am start -n com.dawray.edity.app/com.dawray.edity.MainActivity
for _ in $(seq 1 30); do sleep 5; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb shell cat /sdcard/ui.xml | grep -qE "in your gallery|export didn" && break; done
shot app-8-exported 1
tap "Back to editing"; shot app-9-back 4
. ci/pick.sh
adb logcat -d > "$out/logcat.txt"

# Text and small pictures in the log, so a run can be read without downloading anything.
cat "$out"/files/report.txt
grep -E -A12 "FATAL EXCEPTION|ANR in com.dawray" "$out/logcat.txt" | head -60
grep -E "Exporter|reclaim|media.codec.*(died|crash)|mediacodec.*died|lowmemorykiller|Fatal signal" "$out/logcat.txt" | tail -30
picture() { echo "PICTURE $1"; base64 -w 0 "$2"; echo; echo "END"; }
ffmpeg -v error -y -i "$out/files/export.mp4" -vf "fps=2,scale=216:-1,tile=8x5" -frames:v 1 -q:v 5 "$out/export.jpg" && picture export "$out/export.jpg"
ffmpeg -v error -y -pattern_type glob -i "$out/app-*.png" -vf "scale=270:-1,tile=9x1" -frames:v 1 -q:v 4 "$out/app.jpg" && picture app "$out/app.jpg"
ffmpeg -v error -y -i "$out/files/speed.mp4" -vf "fps=4,scale=150:-1,tile=11x2" -frames:v 1 -q:v 5 "$out/speed.jpg" && picture speed "$out/speed.jpg"
ffmpeg -v error -y -pattern_type glob -i "$out/edit-*.png" -vf "scale=300:-1,tile=9x1" -frames:v 1 -q:v 4 "$out/edit.jpg" && picture edit "$out/edit.jpg"
ffmpeg -v error -y -pattern_type glob -i "$out/check-*.png" -vf "scale=360:-1,tile=6x1" -frames:v 1 -q:v 4 "$out/check.jpg" && picture check "$out/check.jpg"
picture pick "$out/pick.jpg"
grep -E "FATAL EXCEPTION|ANR in com.dawray" "$out/logcat.txt" && exit 1
crashed && exit 1
grep -q "^OK (" "$out/tests.txt"
