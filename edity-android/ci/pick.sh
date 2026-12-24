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
home; tap "Edit a new video"; choose pick-1-home; shot pick-1-home-b 5; echo "PICK 1 after: $(seen)"
echo "PROBE survived"; ffmpeg -v error -y -i "$out/pick-1-home-b.png" -vf scale=300:-1 "$out/p.jpg"; exit 0
