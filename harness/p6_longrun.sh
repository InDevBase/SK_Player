#!/usr/bin/env bash
# Continuous long playback test with checkpoints (default 65 minutes).
# Run through real media decoding with the player foreground, chrome hidden, in landscape.
# Usage: harness/p6_longrun.sh [minutes] [media-id]
set -u
cd "$(dirname "$0")"
. ./ui_tap.sh
OUT=/home/ubuntu/SK-4.2/research/4.2-evidence/p6
mkdir -p "$OUT"
MIN="${1:-65}"
ID="${2:-}"
ACT=$PKG/com.skplayer.app.ui.player4.Player4Activity
TSV="$OUT/longrun-${MIN}min.tsv"
: > "$TSV"
row(){ printf '%s\t%s\t%s\n' "$1" "$2" "$3" >> "$TSV"; echo "  $1: $2 ($3)"; }
cmd(){ $A shell am broadcast -a $PKG.DEBUG --es cmd "$1" >/dev/null 2>&1; sleep "${2:-0.6}"; }
report(){ $A logcat -c; cmd report 0.8; }
field(){ pfield "$1"; }
pss(){ $A shell dumpsys meminfo $PKG 2>/dev/null | sed -n 's/.*TOTAL PSS: *\([0-9]*\).*/\1/p' | head -1; }
ticks(){ local pid; pid=$($A shell pidof $PKG 2>/dev/null | tr -d '\r' | awk '{print $1}'); [ -z "$pid" ] && { echo 0; return; }; $A shell "cat /proc/$pid/stat 2>/dev/null" | awk '{print $14+$15}'; }

if [ -z "$ID" ]; then
  ID=$($A shell "content query --uri content://media/external/video/media --projection _id:_display_name" 2>/dev/null \
    | grep "long_70min" | sed -n 's/.*_id=\([0-9]*\).*/\1/p' | head -1)
fi
if [ -z "$ID" ]; then
  echo "long-run media not found (push a long_70min.mp4 to /sdcard/Movies and scan it)"
  exit 2
fi

$A shell cmd statusbar collapse >/dev/null 2>&1 || true
$A shell wm size 1920x1080 >/dev/null 2>&1; sleep 1.5
$A shell svc power stayon true >/dev/null 2>&1 || true
$A shell pm grant $PKG android.permission.READ_EXTERNAL_STORAGE 2>/dev/null || true
$A shell "run-as $PKG sh -c 'rm -f shared_prefs/sk_player_background.xml'" 2>/dev/null || true
$A shell am force-stop $PKG; sleep 0.8
$A logcat -c
$A shell am start -n $ACT --es uri "content://media/external/video/media/$ID" --es title "long_70min.mp4" >/dev/null 2>&1
sleep 5
cmd hold 0.4
report
row launch "playing=$(field playing) dur=$(field dur) clip=$(field clip)" "geometry 1920x1080 foreground"
cmd "seek:1000" 0.8
cmd hide 0.4
report
START=$(date +%s)
last_t=$(ticks)
last_pss=$(pss)
echo "started at $(date -u +%H:%M:%SZ), media id $ID" >> "$TSV"
while true; do
  sleep 60
  NOW=$(date +%s)
  EL=$(( (NOW - START) / 60 ))
  # every 5 minutes (and at 30/60) sample resources and the engine position
  if [ $((EL % 5)) -eq 0 ]; then
    t=$(ticks); dt=$((t - last_t)); last_t=$t
    m=$(pss)
    crashes=$($A logcat -d -t 400 2>/dev/null | grep -cE "FATAL EXCEPTION|ANR in com.skplayer.app.preview")
    $A logcat -c
    report
    pos=$(field livePos); play=$(field playing); err=$(field err); dur=$(field dur)
    row "checkpoint-${EL}m" "playing=$play livePos=$pos dur=$dur pss=${m:-?}kB cpu_ticks_5m=$dt crashes=$crashes" "err=$err"
    if [ "${crashes:-1}" != "0" ]; then row "FAIL-crash-${EL}m" "crashes=$crashes" ""; fi
  fi
  if [ "$EL" -ge "$MIN" ]; then break; fi
done
report
row final "playing=$(field playing) livePos=$(field livePos) dur=$(field dur) pss=$(pss)kB" "elapsed=${MIN}m"
$A shell am force-stop $PKG; sleep 0.6
$A shell svc power stayon false >/dev/null 2>&1 || true
$A shell wm size reset >/dev/null 2>&1
echo "wrote $TSV"
