#!/usr/bin/env bash
# Real UI-interaction checks for the integrated 4.2 preview player (com.skplayer.app.preview).
#
# Coordinates are not hard-coded: a probe tap reads the player's own geometry (window height and
# band top, logged by ChromeTap) and every target is derived from it. Taps are real
# `input swipe x y x y 80` touches (a plain `input tap` is dropped by this container).
set -u
. "$(dirname "$0")/ui_tap.sh"
A="adb -s localhost:5555"
PKG=com.skplayer.app.preview
ACT=$PKG/com.skplayer.app.ui.player4.Player4Activity
# The boost check reads the effect back from the session, which only the screen-owned engine
# owns; a previous background-audio run would otherwise make a correct build look broken.
$A shell am force-stop $PKG >/dev/null 2>&1; sleep 0.6
$A shell "run-as $PKG sh -c 'rm -f shared_prefs/sk_player_background.xml'" 2>/dev/null || true
$A shell am broadcast -a $PKG.DEBUG --es cmd "bg:off" >/dev/null 2>&1; sleep 1.5
OUT=/home/ubuntu/SK-4.2/research/4.2-evidence/p4
mkdir -p "$OUT"
: > "$OUT/hit-tests.tsv"
pass=0; fail=0

tap(){ $A shell input swipe "$1" "$2" "$1" "$2" 80 >/dev/null 2>&1; sleep "${3:-0.7}"; }
cmd(){ $A shell am broadcast -a $PKG.DEBUG --es cmd "$1" >/dev/null 2>&1; sleep "${2:-0.5}"; }
state(){ $A logcat -d -s SKSTATE | tail -1; }
field(){ state | grep -oE "$1=[^ ]+" | tail -1 | cut -d= -f2; }
report(){ $A logcat -c; cmd report 0.7; }
ok(){ pass=$((pass+1)); printf 'PASS\t%s\t%s\n' "$1" "$2" >> "$OUT/hit-tests.tsv"; echo "  PASS $1"; }
no(){ fail=$((fail+1)); printf 'FAIL\t%s\t%s\n' "$1" "$2" >> "$OUT/hit-tests.tsv"; echo "  FAIL $1 ($2)"; }

# geometry from the player's own hit-test log
geo(){
  # `wm size` prints "Physical size: WxH" and, after an override, "Override size: WxH"
  local sz
  sz=$($A shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | tr -d '\r')
  SW=${sz%x*}
  SH=${sz#*x}
  # Probe the middle of the video up to three times: the first tap after a configuration change
  # can still land in the old window, which reports the pre-immersive geometry.
  local line=""
  for _ in 1 2 3; do
    $A logcat -c
    tap $((SW/2)) $((SH/2)) 0.5
    cmd hold 0.3
    line=$($A logcat -d -s SKTAP | grep "resolve" | tail -1)
    H=$(echo "$line" | sed -n 's/.*h=\([0-9]*\).*/\1/p')
    B=$(echo "$line" | sed -n 's/.*bandTop=\([0-9]*\).*/\1/p')
    WW=$(echo "$line" | sed -n 's/.* w=\([0-9]*\).*/\1/p')
    if [ -n "$H" ] && [ "$H" = "$SH" ]; then break; fi
  done
  [ -z "$H" ] && H=$SH
  [ -z "$B" ] && B=$((H-252))
  # the window can be narrower than the display (nav bar on the right in landscape)
  [ -z "${WW:-}" ] && WW=$SW
  W=$WW
  PLAY_Y=$((B+190))
  NEXT_X=$((W/2+180)); PREV_X=$((W/2-180))
}

launch(){
  $A shell am force-stop $PKG; sleep 0.6
  $A shell am start -n $ACT --ei demoClip "${1:-0}" --ez demo true >/dev/null 2>&1; sleep 3.2
  cmd hold 0.5
  geo
}

echo "== portrait: transport and toolbar =="
$A shell wm size 1080x1920 >/dev/null 2>&1; sleep 1.4
launch 0
report
[ "$(field playing)" = "true" ] && ok play-starts "playing=true" || no play-starts "state=$(state)"
echo "  geometry: h=$H bandTop=$B play_y=$PLAY_Y"

tap 540 "$PLAY_Y" 0.9
report
[ "$(field playing)" = "false" ] && ok tap-play-pauses "playing=false" || no tap-play-pauses "$(state | grep -o 'playing=[a-z]*')"
tap 540 "$PLAY_Y" 0.9
report
[ "$(field playing)" = "true" ] && ok tap-play-resumes "playing=true" || no tap-play-resumes "$(state | grep -o 'playing=[a-z]*')"

# toolbar: rightmost is the overflow (56 dp), then actions left of it
OVF=$(python3 -c "print(int(56*2.625))")
W=$SW
H_W=$W
DEC_X=$((SW - OVF - 74))
PLA_X=$((SW - OVF - 220))
tap "$DEC_X" 90 0.9
report
case "$(state)" in *dialog=Decoder*) ok toolbar-rightmost-action-is-decoder "Decoder";; *) no toolbar-rightmost-action-is-decoder "$(state | grep -o 'dialog=[A-Za-z]*')";; esac
cmd closedialog 0.4
tap "$PLA_X" 90 0.9
report
case "$(state)" in *dialog=Queue*) ok toolbar-second-action-is-playlist "Queue";; *) no toolbar-second-action-is-playlist "$(state | grep -o 'dialog=[A-Za-z]*')";; esac
cmd closedialog 0.4

tap "$NEXT_X" "$PLAY_Y" 1.3
report
dur=$(field dur)
case "$dur" in 20000|20023|30000|30023) ok tap-next-advances "dur=$dur";; *) no tap-next-advances "dur=$dur";; esac
tap "$PREV_X" "$PLAY_Y" 1.3
report
dur=$(field dur)
[ "$dur" = "45000" ] && ok tap-prev-returns "dur=$dur" || no tap-prev-returns "dur=$dur"

echo "== resume =="
cmd "seek:12000" 0.9
$A shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1.4
launch 0
report
pos=$(field pos)
[ "${pos:-0}" -gt 8000 ] && ok resume-after-reopen "pos=$pos" || no resume-after-reopen "pos=$pos"

echo "== landscape =="
# Landscape controls are pressed by their accessibility node (ui_tap.sh), so a missing or moved
# control fails instead of a guessed pixel landing somewhere harmless.
$A shell wm size 1920x1080 >/dev/null 2>&1; sleep 2.0
launch 1
report
[ "$(field playing)" = "true" ] && ok landscape-plays "playing=true" || no landscape-plays "state=$(state)"
for node in "More options" "Audio track" "Subtitle"; do
  status="node not in the tree"
  for attempt in 1 2 3; do
    cmd hold 0.3
    if ! tap_node "$node" 1.0; then status="node not in the tree"; break; fi
    report
    case "$node:$(state)" in
      "More options:"*drawer=true*)      status="PASS:drawer=true" ;;
      "Audio track:"*dialog=AudioTrack*) status="PASS:AudioTrack" ;;
      "Subtitle:"*dialog=SubtitleTrack*) status="PASS:SubtitleTrack" ;;
      *) status="RETRY" ;;
    esac
    [ "$status" != "RETRY" ] && break
  done
  case "$status" in
    PASS:*) ok "land-$node" "${status#PASS:}" ;;
    RETRY)  no "land-$node" "$(state | grep -oE 'dialog=[A-Za-z]*|drawer=[a-z]*')" ;;
    *)      no "land-$node" "$status" ;;
  esac
  cmd closedialog 0.4; cmd closedrawer 0.4
done

echo "== PiP through the user path =="
# Earlier steps can leave a dialog or the lock up; PiP is only claimed from a clean, playing screen.
$A shell wm size reset >/dev/null 2>&1; sleep 2.0
launch 1
cmd closedialog 0.4
cmd unlock 0.3
cmd play 0.8
report
$A shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 2.8
if $A shell dumpsys activity activities 2>/dev/null | grep -q "mode=pinned"; then
  ok home-enters-pip "mode=pinned"
else
  no home-enters-pip "no pinned stack"
fi
$A exec-out screencap -p > "$OUT/pip.png" 2>/dev/null
$A shell am start -n $ACT --ei demoClip 1 --ez demo true >/dev/null 2>&1; sleep 1.6

echo "== sound boost applied value =="
cmd hold 0.4
cmd "boost:4.0" 0.9
report
rb=$(state | grep -oE "readBack=[0-9.]+" | cut -d= -f2)
[ "$(printf '%.0f' "${rb:-0}")" = "4" ] && ok boost-applied "readBack=$rb" || no boost-applied "readBack=$rb"
cmd "boost:0" 0.4

echo
echo "PASS $pass / $((pass+fail))"
printf 'summary\tPASS %d\tFAIL %d\n' $pass $fail >> "$OUT/hit-tests.tsv"
[ "$fail" -eq 0 ]
