# Adds videos the way a person does: through Edity's own gallery, from every place in the app that asks for one.
# Sourced by emulator.sh once the app is past its first screen.
adb shell mkdir -p /sdcard/Movies
adb push "$FIXTURES/hdr.mp4" /sdcard/Movies/hdr.mp4 > /dev/null; sleep 2
adb push "$FIXTURES/raw.mp4" /sdcard/Movies/talking.mp4 > /dev/null
adb shell touch /sdcard/Movies/talking.mp4
adb shell content call --uri content://media --method scan_volume --arg external_primary > /dev/null; sleep 5
seen() { adb shell rm -f /sdcard/ui.xml; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb shell cat /sdcard/ui.xml | grep -oE '(text|content-desc)="[^"]+"' | cut -d'"' -f2 | tr '\n' '|' | cut -c1-600; echo; }
choose() { sleep 3; shot "$1-a" 1; echo "PICK $1 gallery: $(seen)"; tap "${2:-talking.mp4}"; sleep 2; tap 'Use th'; }
home() { adb shell am force-stop com.dawray.edity.app; adb shell am start -W -n com.dawray.edity.app/com.dawray.edity.MainActivity > /dev/null; sleep 4; }
home; tap "Edit a new video"; choose pick-1-home; shot pick-1-home-b 5; echo "PICK 1 after: $(seen)"
home; tap "Normal editing"; sleep 2; tap "New edit"; choose pick-2-normal; shot pick-2-normal-b 8; echo "PICK 2 after: $(seen)"
tap "Add clips"; choose pick-3-add; shot pick-3-add-b 4; echo "PICK 3 after: $(seen)"
home; tap "AI editing"; sleep 2; tap "Edit my clips"; choose pick-4-ai; shot pick-4-ai-b 3; tap "Edit it"; sleep 6; shot pick-4-ai-c 4; echo "PICK 4 after: $(seen)"
# A second video while the first edit is still going: it has to say so, not drop the clips.
adb shell input keyevent BACK; sleep 3; tap "AI editing"; sleep 2; tap "Edit my clips"; shot pick-4-ai-d 3; echo "PICK 4 second: $(seen)"
# HDR. This virtual phone can't play it, so here it only has to say so.
home; tap "Normal editing"; sleep 2; tap "New edit"; choose pick-4-hdr "hdr.mp4"; shot pick-4-hdr-b 6; echo "PICK HDR after: $(seen)"
# Again and again: it once closed the app, but only now and then.
for n in 1 2 3 4 5 6; do
  adb shell pidof com.dawray.edity.app > /dev/null || { echo "PICK HDR closed Edity before try $n"; break; }
  home; tap "Normal editing"; sleep 2; tap "New edit"; choose pick-hdr-$n "hdr.mp4"; rm -f "$out/pick-hdr-$n-a.png"; sleep 6
done
adb logcat -d > "$out/hdr.txt"; grep -m6 "SharedDisplay" "$out/hdr.txt" | cut -c1-200
if grep -q "Fatal signal" "$out/hdr.txt"; then echo "BEFORE THE CRASH"; grep -m1 -B 1500 "Fatal signal" "$out/hdr.txt" | grep -vE "MediaProvider|chatty|ActivityTaskManager|WindowManager|uiautomator|Finsky|GoogleApi" | tail -170 | cut -c1-230; fi
# The phone closes Edity whenever it's out of sight, as phones short of memory do.
adb shell settings put global always_finish_activities 1
home; tap "AI editing"; sleep 2; tap "Edit my clips"; choose pick-5-killed; shot pick-5-killed-b 5; echo "PICK 5 after: $(seen)"
adb shell settings put global always_finish_activities 0
# Android 14 can lose a start that comes right behind a wipe: the opening picture shows, but no app is started. So wait first.
adb shell pm clear com.dawray.edity.app > /dev/null; sleep 8; home
fresh=$(seen); echo "PICK 6 fresh: $fresh"
echo "$fresh" | grep -q "Start editing" || { echo "A FRESH INSTALL DIDN'T OPEN, process: $(adb shell pidof com.dawray.edity.app)"; exit 1; }
# A fresh install: say no first, then allow it.
tap "Add videos"; sleep 2; shot pick-6-ask 1; tap "Show my videos"; sleep 3; shot pick-6-dialog 1; echo "PICK 6 asks: $(seen)"
tap "Don.t allow"; sleep 2; shot pick-6-no 1; echo "PICK 6 said no: $(seen)"
adb shell pm grant com.dawray.edity.app android.permission.READ_MEDIA_VIDEO; tap "Close"; sleep 1; tap "Add videos"; choose pick-6-reference; shot pick-6-reference-b 6; echo "PICK 6 after: $(seen)"
ffmpeg -v error -y -pattern_type glob -i "$out/pick-*.png" -vf "scale=240:-1,tile=9x2" -frames:v 1 -q:v 4 "$out/pick.jpg"
