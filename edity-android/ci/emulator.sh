#!/usr/bin/env bash
# Boots an Android emulator, runs the real edit on it, and brings back the video and screenshots.
set -uo pipefail
out=$1; mkdir -p "$out"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
export ANDROID_AVD_HOME="$HOME/avd"; mkdir -p "$ANDROID_AVD_HOME"
image="system-images;android-${API:-34};google_apis;x86_64"
yes | sdkmanager "$image" emulator platform-tools > /dev/null
echo no | avdmanager create avd -n edity -k "$image" -d pixel_6 --force
emulator -avd edity -no-window -no-audio -no-boot-anim -no-snapshot -gpu ${GPU:-swiftshader_indirect} -memory 6144 -cores 4 > "$out/emulator.log" 2>&1 &
sleep 15; cat "$out/emulator.log"
timeout 400 adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done' || { cat "$out/emulator.log"; exit 1; }
adb shell settings put global window_animation_scale 0
adb install -r -g app/build/outputs/apk/debug/app-debug.apk || exit 1
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
adb shell mkdir -p /data/local/tmp/edity
adb push "$FIXTURES/raw.mp4" "$FIXTURES/reference.mp4" /data/local/tmp/edity/
adb shell chmod -R a+rX /data/local/tmp/edity
adb logcat -c
f=/sdcard/Android/data/com.dawray.edity.app/files
if [ -n "${VOICE:-}" ]; then
  timeout 600 adb shell am instrument -w -e class com.dawray.edity.VoiceProbe com.dawray.edity.app.test/androidx.test.runner.AndroidJUnitRunner
  adb logcat -d -s VoiceCleaner NativeDeepFilterNet; adb pull $f "$out/"; ls -la "$out/files"
  for w in before clean-a before16 after16; do ffmpeg -v error -y -i "$out/files/$w.wav" -t 14 -c:a flac "$out/$w.flac"; echo "SOUND $w"; base64 -w 0 "$out/$w.flac"; echo; echo SOUNDEND; done
fi
adb shell am start -W -n com.dawray.edity.app/com.dawray.edity.MainActivity
for n in $(seq 1 16); do
  sleep 5
  if ! kill -0 %1 2>/dev/null; then echo "PROBE $GPU: the emulator died within $((n*5)) s"; tail -25 "$out/emulator.log"; exit 1; fi
  timeout 20 adb exec-out screencap -p > "$out/p.png"; echo "PROBE $GPU: alive at $((n*5)) s"
  [ $n = 4 ] && { timeout 30 adb shell uiautomator dump /sdcard/u.xml; timeout 20 adb shell am force-stop com.dawray.edity.app; timeout 30 adb shell am start -W -n com.dawray.edity.app/com.dawray.edity.MainActivity; }
  [ $n = 3 ] && timeout 20 adb shell input tap 540 2200
done
ffmpeg -v error -y -i "$out/p.png" -vf scale=360:-1 -q:v 4 "$out/p.jpg"; echo "PICTURE probe-$GPU"; base64 -w 0 "$out/p.jpg"; echo; echo END
