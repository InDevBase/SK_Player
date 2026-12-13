#!/usr/bin/env bash
# Session LAND-MX - MX Player 3.7.1 in fullscreen landscape (1920x1080).
# Same video for both players: demo_multitrack.mkv (2 audio tracks + embedded SRT).
# States 1-13 follow the owner's landscape review list 1:1.
set -u
EV=/home/ubuntu/SK-4.2/research/4.2-evidence
source "$EV/harness/lib.sh"
OUT="$EV/land/mx"
mkdir -p "$OUT/screens" "$OUT/trees" "$OUT/notes"
MAN="$EV/land/manifest-mx.tsv"
printf "step\tstatus\tnote\n" > "$MAN"
ADB="adb -s localhost:5555"

cap() {
  local name="$1" note="$2"
  $ADB exec-out screencap -p > "$OUT/screens/$name.png" 2>/dev/null
  $ADB shell dumpsys activity top -a > "$OUT/notes/$name.dumpsys.txt" 2>/dev/null
  $ADB shell rm -f /sdcard/ui.xml >/dev/null 2>&1
  $ADB shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  $ADB pull /sdcard/ui.xml "$OUT/trees/$name.a11y.xml" >/dev/null 2>&1
  python3 "$EV/harness/viewparse.py" "$OUT/notes/$name.dumpsys.txt" --all > "$OUT/trees/$name.viewall.txt" 2>&1
  python3 "$EV/harness/uiparse.py" "$OUT/trees/$name.a11y.xml" > "$OUT/trees/$name.a11y.txt" 2>&1
  { echo "name: $name"; echo "utc: $(date -u +%Y-%m-%dT%H:%M:%SZ)"; echo "note: $note"
    echo "display: $($ADB shell wm size | tr -d '\r')"; } > "$OUT/notes/$name.meta"
  if [ -s "$OUT/screens/$name.png" ]; then printf "%s\tOK\t%s\n" "$name" "$note" >> "$MAN"
  else printf "%s\tFAIL\t%s\n" "$name" "$note" >> "$MAN"; fi
  echo "  $name $([ -s "$OUT/screens/$name.png" ] && identify -format '%wx%h' "$OUT/screens/$name.png" 2>/dev/null)"
}

open_land() {
  $ADB shell am force-stop com.mxtech.videoplayer.ad; sleep 1.2
  $ADB shell am start -a android.intent.action.VIEW \
    -n com.mxtech.videoplayer.ad/com.mxtech.videoplayer.ad.ActivityScreen \
    -d "file:///sdcard/Movies/SKFixtures/demo_multitrack.mkv" >/dev/null 2>&1
  sleep 3.2; dismiss_resume >/dev/null 2>&1; sleep 0.5
}
chrome_up() { $ADB shell input tap 960 300; sleep 0.8; }
playpause() { $ADB shell input tap 960 894; sleep 0.5; }
drawer_open() { chrome_up; $ADB shell input tap 1867 126; sleep 0.9; }

# drag <x1> <y1> <x2> <y2> <ms> <capture-after> <name> <note>
drag() {
  local x1="$1" y1="$2" x2="$3" y2="$4" ms="$5" wait_at="$6" name="$7" note="$8"
  ( $ADB shell input swipe "$x1" "$y1" "$x2" "$y2" "$ms" >/dev/null 2>&1 ) &
  sleep "$wait_at"
  $ADB exec-out screencap -p > "$OUT/screens/$name.png" 2>/dev/null
  wait
  $ADB shell dumpsys activity top -a > "$OUT/notes/$name.dumpsys.txt" 2>/dev/null
  { echo "name: $name"; echo "utc: $(date -u +%Y-%m-%dT%H:%M:%SZ)"; echo "note: $note (mid-drag)"; } > "$OUT/notes/$name.meta"
  printf "%s\tOK\t%s\n" "$name" "$note (mid-drag capture)" >> "$MAN"
  echo "  $name [mid-drag]"
}

echo "== MX landscape =="
open_land
chrome_up
cap "L01-chrome" "fullscreen playback, controls visible"
$ADB shell input tap 960 300; sleep 1.0
cap "L02-hidden" "controls hidden"
chrome_up; playpause
cap "L03-paused" "paused with controls visible"
playpause; sleep 0.4; chrome_up
drag 500 767 1500 767 1600 0.9 "L04-seekbar-drag" "seekbar drag with transport visible"
sleep 0.3; chrome_up
drag 320 760 320 300 1400 0.8 "L05-brightness" "brightness gesture, left third"
sleep 0.4; chrome_up
drag 1600 760 1600 300 1400 0.8 "L06-volume" "volume gesture, right third"
sleep 0.4; chrome_up
drag 700 400 1400 400 1500 0.85 "L07-seek-gesture" "horizontal seek on the video area"
sleep 0.5; chrome_up; playpause
$ADB shell input tap 98 894; sleep 1.0
cap "L08-locked" "screen locked"
$ADB shell input tap 98 894; sleep 0.8; playpause
chrome_up
cap "L09-subtitle" "subtitle above the chrome"
$ADB shell input tap 960 300; sleep 0.8
cap "L09b-subtitle-hidden" "subtitle at the bottom edge, chrome hidden"
chrome_up; drawer_open
cap "L12-overflow" "overflow drawer, root rows"
tap_by_text "Display" >/dev/null 2>&1; sleep 0.7
tap_by_text "Aspect Ratio" >/dev/null 2>&1; sleep 0.9
cap "L11-aspect" "aspect ratio dialog"
back; sleep 0.4; back; sleep 0.4
chrome_up; drawer_open
tap_by_text "Display" >/dev/null 2>&1; sleep 0.7
tap_by_text "Video zoom" >/dev/null 2>&1; sleep 0.9
cap "L13-zoom" "video zoom dialog"
back; sleep 0.4; back; sleep 0.4
chrome_up; drawer_open
tap_by_text "Audio" >/dev/null 2>&1; sleep 0.7
tap_by_text "Audio Track" >/dev/null 2>&1; sleep 0.9
cap "L10-audio-track" "audio track list"
back; sleep 0.3; back; sleep 0.3; back

echo "done -> $MAN"
awk -F'\t' 'NR>1{c[$2]++} END{for(k in c) print k, c[k]}' "$MAN"
