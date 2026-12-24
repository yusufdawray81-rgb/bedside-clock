# Adds videos the way a person does: through Edity's own gallery, from every place in the app that asks for one.
# Sourced by emulator.sh once the app is past its first screen.
adb shell mkdir -p /sdcard/Movies
adb push "$FIXTURES/hdr.mp4" /sdcard/Movies/hdr.mp4 > /dev/null; sleep 2
adb push "$FIXTURES/raw.mp4" /sdcard/Movies/talking.mp4 > /dev/null
adb shell touch /sdcard/Movies/talking.mp4
adb shell content call --uri content://media --method scan_volume --arg external_primary > /dev/null; sleep 5
seen() { adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb shell cat /sdcard/ui.xml | grep -oE '(text|content-desc)="[^"]+"' | cut -d'"' -f2 | tr '\n' '|' | cut -c1-600; echo; }
choose() { sleep 3; shot "$1-a" 1; echo "PICK $1 gallery: $(seen)"; tap "${2:-talking.mp4}"; sleep 2; tap 'Use th'; }
home() { adb shell am force-stop com.dawray.edity.app; adb shell am start -W -n com.dawray.edity.app/com.dawray.edity.MainActivity > /dev/null; sleep 4; }
APP=com.dawray.edity.app
for n in $(seq 1 25); do
  adb shell settings put global always_finish_activities 1
  home; tap "AI editing"; sleep 2; tap "Edit my clips"; sleep 3; tap talking.mp4; sleep 2; tap 'Use th'; sleep 5
  adb shell settings put global always_finish_activities 0
  adb logcat -c
  echo "clear $n: $(adb shell pm clear $APP)"
  t0=$(date +%s); adb shell am start -W -n $APP/com.dawray.edity.MainActivity | grep -E "Status|TotalTime|Launch" | tr '\n' ' '; sleep 4
  adb shell rm -f /sdcard/ui.xml
  s=$(seen); echo "FRESH $n in $(( $(date +%s) - t0 ))s: ${s:0:80}"
  if ! echo "$s" | grep -q "edi"; then
    echo "FROZEN at $n"; "$(type -P adb)" root; sleep 4
    pid=$(adb shell pidof $APP); echo "pid=$pid"; adb shell ps -A -o PID,STAT,NAME | grep -E "dawray|surfacefl|system_server"
    adb shell ps -T -p "$pid" -o TID,STAT,PCPU,WCHAN,CMD | head -60
    adb shell debuggerd -b "$pid" | head -400
    adb shell kill -3 "$pid"; sleep 6; adb shell 'f=$(ls -t /data/anr | head -1); cat /data/anr/$f' | grep -A60 '"main"\|"RenderThread"' | head -160
    adb shell dumpsys activity activities | head -60
    adb logcat -d | grep -v "chatty\|Finsky" | tail -250 | cut -c1-240
    exit 1
  fi
  adb shell pm grant $APP android.permission.READ_MEDIA_VIDEO; tap "Start editing"; sleep 3
done
echo "NEVER FROZE"; exit 0
