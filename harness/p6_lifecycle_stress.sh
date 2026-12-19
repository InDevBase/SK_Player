#!/usr/bin/env bash
# Repeated lifecycle transitions stress for the preview.6 build (10 cycles):
# launch -> home -> return (new intent) -> rotation round trip -> drawer/dialog/lock interactions,
# with background-audio on/off cycles in 3 of the rounds. Records crashes, PSS and final state.
set -u
cd "$(dirname "$0")"
. ./ui_tap.sh
OUT=/home/ubuntu/SK-4.2/research/4.2-evidence/p6
mkdir -p "$OUT"
TSV="$OUT/lifecycle-stress.tsv"
: > "$TSV"
ACT=$PKG/com.skplayer.app.ui.player4.Player4Activity
MAIN=$PKG/com.skplayer.app.MainActivity
row(){ printf '%s\t%s\t%s\n' "$1" "$2" "$3" >> "$TSV"; echo "  $1: $2"; }
cmd(){ $A shell am broadcast -a $PKG.DEBUG --es cmd "$1" >/dev/null 2>&1; sleep "${2:-0.5}"; }
report(){ $A logcat -c; cmd report 0.7; }
field(){ pfield "$1"; }
pss(){ $A shell dumpsys meminfo $PKG 2>/dev/null | sed -n 's/.*TOTAL PSS: *\([0-9]*\).*/\1/p' | head -1; }

$A shell cmd statusbar collapse >/dev/null 2>&1 || true
$A shell wm size reset >/dev/null 2>&1; $A shell settings put system user_rotation 0; sleep 1.2
$A shell pm grant $PKG android.permission.READ_EXTERNAL_STORAGE 2>/dev/null || true
$A shell "run-as $PKG sh -c 'rm -f shared_prefs/sk_player_background.xml'" 2>/dev/null || true
$A shell am force-stop $PKG; sleep 0.8
$A logcat -c
pss0=$(pss)
crashes_total=0
fail=0
for cycle in $(seq 1 10); do
  # launch the real 60 s clip (explicit start at the beginning so each cycle is comparable)
  $A shell am start -n $ACT --es uri "content://media/external/video/media/53" --es title "long_60s.mp4" --el startMs 0 >/dev/null 2>&1
  sleep 3.2
  cmd "seek:3000" 0.6
  report
  st="play=$(field playing) pos=$(field livePos)"
  [ "$(field playing)" = "true" ] || { fail=1; st="$st LAUNCH-FAIL"; }
  # home, then return with the same explicit intent (singleTop -> onNewIntent)
  $A shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 1.4
  $A shell am start -n $ACT --es uri "content://media/external/video/media/53" --es title "long_60s.mp4" >/dev/null 2>&1
  sleep 2.2; report
  [ "$(field playing)" = "true" ] || { fail=1; st="$st HOME-RETURN-FAIL"; }
  # rotation round trip
  $A shell wm size 1920x1080 >/dev/null 2>&1; sleep 1.6
  report
  [ "$(field playing)" = "true" ] || { fail=1; st="$st LAND-FAIL"; }
  $A shell wm size reset >/dev/null 2>&1; sleep 1.6
  report
  [ "$(field playing)" = "true" ] || { fail=1; st="$st PORT-FAIL"; }
  # drawer, dialog, lock, unlock via the debug bridge (same state paths as the taps)
  cmd hold 0.3; cmd "drawer:root" 0.5; cmd closedrawer 0.4
  cmd "dialog:settings" 0.6; cmd closedialog 0.4
  cmd lock 0.4; cmd unlock 0.4
  cmd "seek:4000" 0.5
  # every third cycle: background audio on -> home -> return -> off
  if [ $((cycle % 3)) -eq 0 ]; then
    cmd "bg:on" 4.5; report
    [ "$(field owner)" = "process" ] || { fail=1; st="$st BG-ON-FAIL"; }
    $A shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 1.5
    $A shell am start -n $ACT --es uri "content://media/external/video/media/53" --es title "long_60s.mp4" >/dev/null 2>&1
    sleep 2.2; report
    cmd "bg:off" 4.0; report
    [ "$(field owner)" = "screen" ] || { fail=1; st="$st BG-OFF-FAIL"; }
  fi
  crash=$($A logcat -d -t 500 2>/dev/null | grep -cE "FATAL EXCEPTION|ANR in com.skplayer.app.preview")
  crashes_total=$((crashes_total + crash))
  $A logcat -c
  row "cycle-$cycle" "$st pss=$(pss)kB crashes=$crash" "$([ $((cycle % 3)) -eq 0 ] && echo 'bg-cycle' || echo 'screen-only')"
done
# final back-to-library and relaunch
$A shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
$A shell am start -n $MAIN >/dev/null 2>&1; sleep 3
$A shell am force-stop $PKG; sleep 0.6
pss1=$(pss)
row summary "crashes_total=$crashes_total fail=$fail pss_before=$pss0 pss_after=$pss1" "10 cycles: launch/home/return/rotation/drawer/dialog/lock + 3 background cycles"
$A shell wm size reset >/dev/null 2>&1
echo "wrote $TSV"
[ "$fail" -eq 0 ] && [ "$crashes_total" -eq 0 ]
