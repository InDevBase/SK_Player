#!/usr/bin/env bash
# Session ARCH-2 - the dialogs behind the playback drawer (MX Player 3.7.1).
# The drawer only opens while the video is playing (a paused player drops the toolbar),
# so every state here is entered with the tap-tap rhythm and captured immediately.
set -u
EV=/home/ubuntu/SK-4.2/research/4.2-evidence
source "$EV/harness/lib.sh"
MAN="$EV/manifest-arch2.tsv"
SHOT="$EV/arch"
rm -f "$MAN"; printf "step\tstatus\tnote\n" > "$MAN"

cap_dump() {
  local name="$1" note="$2"
  adb -s localhost:5555 shell dumpsys activity top -a > "$SHOT/notes/$name.dumpsys.txt" 2>/dev/null
  adb -s localhost:5555 shell rm -f /sdcard/ui.xml >/dev/null 2>&1
  adb -s localhost:5555 shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb -s localhost:5555 pull /sdcard/ui.xml "$SHOT/trees/$name.a11y.xml" >/dev/null 2>&1
  python3 "$EV/harness/viewparse.py" "$SHOT/notes/$name.dumpsys.txt" --all > "$SHOT/trees/$name.viewall.txt" 2>&1
  python3 "$EV/harness/uiparse.py" "$SHOT/trees/$name.a11y.xml" > "$SHOT/trees/$name.a11y.txt" 2>&1
  { echo "name: $name"; echo "utc: $(date -u +%Y-%m-%dT%H:%M:%SZ)"; echo "note: $note"
    echo "display: $($ADB shell wm size | tr -d '\r')"; } > "$SHOT/notes/$name.meta"
  [ -s "$SHOT/screens/$name.png" ] && printf "%s\tOK\t%s\n" "$name" "$note" >> "$MAN" \
                                   || printf "%s\tFAIL\t%s\n" "$name" "$note" >> "$MAN"
  echo "  captured $name"
}
cap() { adb -s localhost:5555 exec-out screencap -p > "$SHOT/screens/$1.png" 2>/dev/null; cap_dump "$1" "$2"; }

open_fresh() {
  $ADB shell am force-stop com.mxtech.videoplayer.ad; sleep 1.0
  $ADB shell am start -a android.intent.action.VIEW \
    -n com.mxtech.videoplayer.ad/com.mxtech.videoplayer.ad.ActivityScreen \
    -d "file:///sdcard/Movies/SKFixtures/long_feature.mkv" >/dev/null 2>&1
  sleep 3.0; dismiss_resume >/dev/null 2>&1; sleep 0.4
}
drawer() { $ADB shell input tap 540 960; sleep 0.3; $ADB shell input tap 1027 136; sleep 0.8; }

echo "== drawer dialogs =="
open_fresh; drawer
tap_by_text "Play" >/dev/null 2>&1; sleep 0.7; cap "C01-drawer-play" "drawer > Play, row order"
tap_by_text "Speed" >/dev/null 2>&1; sleep 0.9; cap "C02-speed-dialog" "Play > Speed dialog"
back; back; sleep 0.3

open_fresh; drawer
tap_by_text "Play" >/dev/null 2>&1; sleep 0.7
tap_by_text "A - B Repeat" >/dev/null 2>&1; sleep 0.9; cap "C03-ab-repeat" "Play > A-B Repeat"
back; back; sleep 0.3

open_fresh; drawer
tap_by_text "Audio" >/dev/null 2>&1; sleep 0.7; cap "C04-drawer-audio" "drawer > Audio, row order"
tap_by_text "Audio Track" >/dev/null 2>&1; sleep 0.9; cap "C05-audio-track" "Audio > Audio Track list"
back; back; back; sleep 0.3

open_fresh; drawer
tap_by_text "Subtitle" >/dev/null 2>&1; sleep 0.7; cap "C06-drawer-subtitle" "drawer > Subtitle, row order"
tap_by_text "Panel" >/dev/null 2>&1; sleep 1.0; cap "C07-subtitle-panel" "Subtitle > Panel"
back; back; back; sleep 0.3

open_fresh; drawer
tap_by_text "Tools" >/dev/null 2>&1; sleep 0.7; cap "C08-drawer-tools" "drawer > Tools, row order"
tap_by_text "Settings" >/dev/null 2>&1; sleep 1.4; cap "C09-settings-screen" "Tools > Settings (full settings)"
back; sleep 0.6
cap "C10-settings-back" "back from settings, player restored"
back; back; sleep 0.3

open_fresh; drawer
tap_by_text "Tools" >/dev/null 2>&1; sleep 0.7
tap_by_text "Properties" >/dev/null 2>&1; sleep 1.0; cap "C11-properties" "Tools > Properties"
back; back; sleep 0.3

echo "== lock (retry: the earlier dump came back empty) =="
open_fresh
$ADB shell input tap 540 960; sleep 0.35
$ADB shell input tap 98 1859; sleep 1.0
cap "C12-locked" "transport > lock: chrome hidden, unlock chip"
$ADB shell input tap 540 960; sleep 0.5
cap "C13-locked-tap" "locked: tap swallowed"
$ADB shell input tap 98 1859; sleep 0.7
cap "C14-unlocked" "unlock chip tapped: chrome back"

echo "== subtitle rendering with chrome up / down =="
open_fresh
$ADB shell input tap 540 960; sleep 0.35
$ADB shell input keyevent 127; sleep 0.4      # pause so the cue holds
$ADB shell input tap 539 1733; sleep 0.5       # nudge the timeline into a cue
cap "C15-subtitle-chrome" "paused, subtitle cue with the chrome up"
$ADB shell input keyevent 126; sleep 0.3
$ADB shell input tap 540 960; sleep 0.9
cap "C16-subtitle-hidden" "subtitle with the chrome hidden"

printf "\n== done ==\n"; column -t -s $'\t' "$MAN"
