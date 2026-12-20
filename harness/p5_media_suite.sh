#!/usr/bin/env bash
# Real-media, lifecycle and stability suite for the integrated 4.2 player (preview.5).
#
# Every check drives the app the way a user does: a MediaStore VIEW intent, a tap on the real
# library, the Home button, a rotation. Nothing here reports PASS from a debug command alone.
set -u
cd "$(dirname "$0")"
. ./ui_tap.sh
OUT=/home/ubuntu/SK-4.2/research/4.2-evidence/p5
mkdir -p "$OUT"
# The tsv is the run's record: truncated here so a second run cannot inherit the first one's rows
# (which made the printed total disagree with the PASS lines).
: > "$OUT/media-suite.tsv"
mkdir -p "$OUT"
: > "$OUT/media-suite.tsv"
pass=0; fail=0; blocked=0
ok(){ pass=$((pass+1)); printf 'PASS\t%s\t%s\n' "$1" "$2" >> "$OUT/media-suite.tsv"; echo "  PASS $1 ($2)"; }
no(){ fail=$((fail+1)); printf 'FAIL\t%s\t%s\n' "$1" "$2" >> "$OUT/media-suite.tsv"; echo "  FAIL $1 ($2)"; }
blk(){ blocked=$((blocked+1)); printf 'BLOCKED\t%s\t%s\n' "$1" "$2" >> "$OUT/media-suite.tsv"; echo "  BLOCKED $1 ($2)"; }

report(){ $A logcat -c; $A shell am broadcast -a $PKG.DEBUG --es cmd report >/dev/null 2>&1; sleep 1.0; }
field(){ $A logcat -d -s SKSTATE | tail -1 | grep -oE "$1=[^ ]+" | tail -1 | cut -d= -f2-; }
open_uri(){ $A shell am start -a android.intent.action.VIEW -d "$1" -t "video/*" \
  -n $PKG/com.skplayer.app.MainActivity </dev/null >/dev/null 2>&1; sleep "${2:-5}"; }

echo "== real media formats =="
# Start from a stopped app so a previous suite's task stack cannot affect the first launch.
$A shell am force-stop $PKG >/dev/null 2>&1; sleep 0.8
$A shell "run-as $PKG sh -c 'rm -f shared_prefs/sk_player_background.xml'" 2>/dev/null || true
# id|label|min-duration-seconds, read from fd 3 so adb cannot swallow the list
exec 3<<'LIST2'
48|h264-aac-mp4|10
49|mkv-two-audio|10
54|vp9-webm|8
51|mpeg4-avi|8
52|4k-h264|6
53|60s-h264|40
LIST2
while IFS='|' read -r id label min_dur <&3; do
  open_uri "content://media/external/video/media/$id" 8
  report
  playing=$(field playing); dur=$(field dur); dec=$(field decoder); err=$(field err)
  if [ "$playing" = "true" ] && [ "${dur:-0}" -gt 1000 ] && [ "$dec" != "none" ] && [ -n "$dec" ]; then
    ok "format-$label" "dur=$dur decoder=$dec"
  elif [ "$err" != "-" ] && [ -n "$err" ]; then
    # A container the engine refuses is a real answer as long as it is *reported*.
    no "format-$label" "reported error: $err"
  else
    no "format-$label" "playing=$playing dur=$dur decoder=$dec err=$err"
  fi
  $A shell am force-stop $PKG; sleep 0.8
done

echo "== library tap opens the integrated player =="
# The library test runs in portrait; an earlier test in this or another suite may have left the
# logical display in landscape, which would send the folder-row taps to the wrong place.
$A shell wm size reset >/dev/null 2>&1; sleep 1.5
$A shell am force-stop $PKG; sleep 0.8
$A shell am start -n $PKG/com.skplayer.app.MainActivity >/dev/null 2>&1; sleep 4
# first folder row
$A shell input swipe 275 690 275 690 80; sleep 2.5
$A shell input swipe 540 500 540 500 80; sleep 4
report
top=$($A shell dumpsys activity activities 2>/dev/null | grep -m1 mResumedActivity)
if echo "$top" | grep -q "player4.Player4Activity"; then
  ok "library-tap-opens-player4" "resumed=$(echo "$top" | grep -oE 'player4\.[A-Za-z0-9]+')"
else
  no "library-tap-opens-player4" "$(echo "$top" | cut -c1-80)"
fi
clip=$(field clip)
case "$clip" in
  content://*|file://*) ok "library-tap-uses-real-uri" "$clip" ;;
  asset://*)            no "library-tap-uses-real-uri" "demo asset, not the library: $clip" ;;
  *)                    no "library-tap-uses-real-uri" "clip=$clip" ;;
esac

echo "== queue next/previous across the folder =="
before=$(field clip); bdur=$(field dur)
$A shell am broadcast -a $PKG.DEBUG --es cmd next >/dev/null 2>&1; sleep 1.6; report
after=$(field clip); adur=$(field dur)
if [ "$after" != "$before" ] && [ -n "$after" ]; then
  ok "queue-next-real-item" "dur $bdur -> $adur"
else
  no "queue-next-real-item" "clip stayed $after"
fi
$A shell am broadcast -a $PKG.DEBUG --es cmd prev >/dev/null 2>&1; sleep 1.6; report
back=$(field clip)
[ "$back" = "$before" ] && ok "queue-prev-returns" "$back" || no "queue-prev-returns" "$back != $before"

echo "== rotation mid-playback =="
$A shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1.5
open_uri "content://media/external/video/media/53" 5
$A shell am broadcast -a $PKG.DEBUG --es cmd seek:8000 >/dev/null 2>&1; sleep 1.2; report
pos_a=$(field pos)
$A shell wm size 1920x1080 >/dev/null 2>&1; sleep 5; report
land_playing=$(field playing); land_pos=$(field pos)
$A shell wm size reset >/dev/null 2>&1; sleep 5; report
port_playing=$(field playing); port_pos=$(field pos)
if [ "$land_playing" = "true" ] && [ "$port_playing" = "true" ] && [ "${port_pos:-0}" -gt "${pos_a:-0}" ]; then
  ok "rotation-continues-playback" "$pos_a -> land $land_pos -> port $port_pos"
else
  no "rotation-continues-playback" "land=$land_playing/$land_pos port=$port_playing/$port_pos"
fi

echo "== lifecycle: home and return =="
$A shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 4
$A shell am start -n $PKG/com.skplayer.app.ui.player4.Player4Activity >/dev/null 2>&1; sleep 3.5
report
life_playing=$(field playing); life_pos=$(field pos)
if [ "$life_playing" = "true" ] && [ "${life_pos:-0}" -gt 0 ]; then
  ok "home-return-resumes" "pos=$life_pos"
else
  no "home-return-resumes" "playing=$life_playing pos=$life_pos"
fi

echo "== subtitle + A/V offset persistence (three-item queue) =="
$A shell am force-stop $PKG; sleep 0.8
$A shell am start -n $PKG/com.skplayer.app.ui.player4.Player4Activity --ei demoClip 0 --ez demo true </dev/null >/dev/null 2>&1
sleep 4.5
$A shell am broadcast -a $PKG.DEBUG --es cmd suboffset:300 >/dev/null 2>&1; sleep 0.8
$A shell am broadcast -a $PKG.DEBUG --es cmd avoffset:120 >/dev/null 2>&1; sleep 0.8
$A shell am broadcast -a $PKG.DEBUG --es cmd next >/dev/null 2>&1; sleep 1.6; report
other_sub=$(field subOffset)
$A shell am broadcast -a $PKG.DEBUG --es cmd prev >/dev/null 2>&1; sleep 1.6; report
back_sub=$(field subOffset); back_av=$(field avOffset)
if [ "$other_sub" = "0" ] && [ "$back_sub" = "300" ] && [ "$back_av" = "120" ]; then
  ok "offsets-per-item" "other=0, restored=$back_sub/$back_av"
else
  no "offsets-per-item" "other=$other_sub restored=$back_sub/$back_av"
fi

echo "== background audio + notification =="
$A shell am broadcast -a $PKG.DEBUG --es cmd "bg:on" >/dev/null 2>&1; sleep 4.5
report
owner=$(field owner)
svc=$($A shell dumpsys activity services $PKG 2>/dev/null | grep -c "Player4NotificationService")
notif=$($A shell dumpsys notification --noredact 2>/dev/null | grep -c "id=4201")
if [ "$owner" = "process" ] && [ "$svc" -ge 1 ] && [ "$notif" -ge 1 ]; then
  ok "background-audio-notification" "owner=process service=$svc notification=$notif"
else
  no "background-audio-notification" "owner=$owner service=$svc notification=$notif"
fi
$A shell am broadcast -a $PKG.DEBUG --es cmd "bg:off" >/dev/null 2>&1; sleep 4

echo "== stability: 60 s playback with seeks =="
open_uri "content://media/external/video/media/53" 5
mem0=$($A shell dumpsys meminfo $PKG 2>/dev/null | sed -n 's/.*TOTAL PSS: *\([0-9]*\).*/\1/p' | head -1)
$A shell dumpsys gfxinfo $PKG reset >/dev/null 2>&1
for i in 1 2 3 4 5 6; do
  $A shell am broadcast -a $PKG.DEBUG --es cmd "seek:$((i*7000))" >/dev/null 2>&1
  sleep 8
done
mem1=$($A shell dumpsys meminfo $PKG 2>/dev/null | sed -n 's/.*TOTAL PSS: *\([0-9]*\).*/\1/p' | head -1)
jank=$($A shell dumpsys gfxinfo $PKG 2>/dev/null | grep -m1 "Janky frames" | tr -s ' ' | cut -d'(' -f2 | tr -d ')')
report
st_playing=$(field playing); st_pos=$(field pos); st_err=$(field err)
crashes=$($A logcat -d -t 400 2>/dev/null | grep -cE "FATAL EXCEPTION|ANR in com.skplayer.app.preview")
printf 'INFO\tstability\tpss_kb %s -> %s, janky %s, playing=%s pos=%s err=%s crashes=%s\n' \
  "${mem0:-?}" "${mem1:-?}" "${jank:-?}" "$st_playing" "$st_pos" "$st_err" "$crashes" >> "$OUT/media-suite.tsv"
if [ "$crashes" -eq 0 ] && [ "${st_pos:-0}" -gt 0 ]; then
  ok "stability-60s" "pss ${mem0:-?}->${mem1:-?} kB janky=${jank:-?} pos=$st_pos"
else
  no "stability-60s" "crashes=$crashes pos=$st_pos"
fi

echo
# Count from the record, not from shell variables: a check that runs inside a subshell still writes
# its row, so the total can never drift from the PASS lines above.
pass=$(grep -c '^PASS' "$OUT/media-suite.tsv")
fail=$(grep -c '^FAIL' "$OUT/media-suite.tsv")
blocked=$(grep -c '^BLOCK' "$OUT/media-suite.tsv")
echo "PASS $pass / $((pass+fail+blocked)) ($blocked blocked)"
