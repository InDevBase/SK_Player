#!/usr/bin/env bash
# Session LAND-SK - SK Player 4.2 prototype in fullscreen landscape (1920x1080).
# Same 13 states as session_land_mx.sh; driven through the debug bridge.
set -u
EV=/home/ubuntu/SK-4.2/research/4.2-evidence
OUT="$EV/land/sk"; mkdir -p "$OUT/screens" "$OUT/trees" "$OUT/notes"
MAN="$EV/land/manifest-sk.tsv"; printf "step\tstatus\tnote\n" > "$MAN"
ADB="adb -s localhost:5555"; PKG=com.skplayer.demo42
cmd(){ $ADB shell am broadcast -a $PKG.DEBUG --es cmd "$1" >/dev/null 2>&1; }
cap(){
  local name="$1" note="$2"
  $ADB exec-out screencap -p > "$OUT/screens/$name.png" 2>/dev/null
  $ADB shell dumpsys activity top -a > "$OUT/notes/$name.dumpsys.txt" 2>/dev/null
  $ADB shell rm -f /sdcard/ui.xml >/dev/null 2>&1
  $ADB shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  $ADB pull /sdcard/ui.xml "$OUT/trees/$name.a11y.xml" >/dev/null 2>&1
  python3 "$EV/harness/uiparse.py" "$OUT/trees/$name.a11y.xml" > "$OUT/trees/$name.a11y.txt" 2>&1
  $ADB logcat -d -s SKSTATE:* > "$OUT/notes/$name.state.txt" 2>/dev/null
  { echo "name: $name"; echo "utc: $(date -u +%Y-%m-%dT%H:%M:%SZ)"; echo "note: $note"
    echo "display: $($ADB shell wm size | tr -d '\r')"; } > "$OUT/notes/$name.meta"
  [ -s "$OUT/screens/$name.png" ] && printf "%s\tOK\t%s\n" "$name" "$note" >> "$MAN" \
    || printf "%s\tFAIL\t%s\n" "$name" "$note" >> "$MAN"
  echo "  $name"
}
open_land(){
  local clip="${1:-1}"
  $ADB shell am force-stop $PKG; sleep 1.0
  $ADB shell am start -n $PKG/.MainActivity --ei clip "$clip" >/dev/null 2>&1
  sleep 2.6; cmd "seek:4000"; sleep 0.5
}
echo "== SK landscape =="
open_land 1; cmd "hold"; sleep 0.8; cmd "chrome"; sleep 0.5
cap "L01-chrome" "fullscreen playback, controls visible"
cmd "hide"; sleep 1.3
cap "L02-hidden" "controls hidden"
cmd "chrome"; sleep 0.4; cmd "pause"; sleep 0.8
cap "L03-paused" "paused with controls visible"
cmd "play"; sleep 0.6; cmd "seek:9000"; sleep 0.9; cmd "hold"
cap "L04-transport" "seekbar and transport controls"
cmd "hud:seek"; sleep 0.5
cap "L07-seek-preview" "horizontal seeking, preview card"
cmd "hud:clear"; sleep 0.3
cmd "hud:brightness"; sleep 0.5
cap "L05-brightness" "brightness gesture feedback"
cmd "hud:clear"; sleep 0.3
cmd "hud:volume"; sleep 0.5
cap "L06-volume" "volume gesture feedback"
cmd "hud:clear"; sleep 0.3; cmd "chrome"; sleep 0.3; cmd "lock"; sleep 1.0
cap "L08-locked" "screen locked"
cmd "unlock"; sleep 0.6; cmd "chrome"; sleep 0.6
cmd "seek:6000"; sleep 0.6; cmd "hold"; sleep 0.3
cap "L09-subtitle" "subtitle above the chrome"
cmd "hide"; sleep 1.2
cap "L09b-subtitle-hidden" "subtitle at the bottom edge, chrome hidden"
cmd "chrome"; sleep 0.3; cmd "dialog:audio"; sleep 0.7
cap "L10-audio-track" "audio track list"
cmd "closedialog"; sleep 0.4; cmd "dialog:aspect"; sleep 0.7
cap "L11-aspect" "aspect ratio dialog"
cmd "closedialog"; sleep 0.4; cmd "drawer:root"; sleep 0.7
cap "L12-overflow" "overflow drawer, root rows"
cmd "closedrawer"; sleep 0.5; cmd "dialog:zoom"; sleep 0.7
cap "L13-zoom" "video zoom dialog"
cmd "closedialog"; sleep 0.4; cmd "scale:1.8"; sleep 0.9; cmd "hold"
cap "L13b-zoom-pan" "zoomed 1.8x, pan active"
cmd "scale:1"; sleep 0.4
echo "done"; awk -F'\t' 'NR>1{c[$2]++} END{for(k in c) print k, c[k]}' "$MAN"
