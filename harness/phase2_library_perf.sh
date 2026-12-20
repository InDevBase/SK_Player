#!/usr/bin/env bash
# Phase 2 — reproducible large-library scroll measurement on the local redroid emulator.
# Usage: harness/phase2_library_perf.sh <label> [reps] [--setup-bulk | --cleanup-bulk]
# Writes research/4.2-evidence/phase2/jank/perf-<label>.tsv
set -u
cd "$(dirname "$0")"
. ./ui_tap.sh
OUT=/home/ubuntu/SK-4.2/research/4.2-evidence/phase2/jank
mkdir -p "$OUT"
LABEL="${1:-run}"; REPS="${2:-3}"; ACTION="${3:-}"
TSV="$OUT/perf-$LABEL.tsv"
: > "$TSV"
ACT=$PKG/com.skplayer.app.MainActivity
DIR=/sdcard/Movies/P6Bulk
SRC=/sdcard/Movies/real_vp9.webm
row(){ printf '%s\t%s\t%s\n' "$1" "$2" "$3" >> "$TSV"; echo "  $1: $2 ($3)"; }
cmd(){ $A shell am broadcast -a $PKG.DEBUG --es cmd "$1" >/dev/null 2>&1; sleep "${2:-0.5}"; }
pss(){ $A shell dumpsys meminfo $PKG 2>/dev/null | sed -n 's/.*TOTAL PSS: *\([0-9]*\).*/\1/p' | head -1; }
gfx_field(){ $A shell dumpsys gfxinfo $PKG 2>/dev/null | tr -d '\r' | grep -m1 "$1" | grep -oE '[0-9]+(\.[0-9]+)?' | head -1; }
gfx_pct(){ $A shell dumpsys gfxinfo $PKG 2>/dev/null | tr -d '\r' | grep -m1 "Janky frames" | grep -oE '[0-9]+\.[0-9]+%' | head -1; }
cpu_ticks(){ local pid; pid=$($A shell pidof $PKG 2>/dev/null | tr -d '\r' | awk '{print $1}'); [ -z "$pid" ] && { echo 0; return; }; $A shell "cat /proc/$pid/stat 2>/dev/null" | awk '{print $14+$15}'; }
ui_center(){ # text -> "x y"
  $A shell uiautomator dump /sdcard/p2p.xml >/dev/null 2>&1; $A pull /sdcard/p2p.xml /tmp/p2p.xml >/dev/null 2>&1
  python3 - "$1" <<'PY'
import re,sys,xml.etree.ElementTree as ET
try: root=ET.parse('/tmp/p2p.xml').getroot()
except Exception: sys.exit(1)
for n in root.iter():
    if n.attrib.get('text')==sys.argv[1]:
        m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.attrib.get('bounds',''))
        if m:
            x1,y1,x2,y2=map(int,m.groups()); print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
sys.exit(1)
PY
}

$A shell wm size reset >/dev/null 2>&1; $A shell settings put system user_rotation 0; $A shell settings put system font_scale 1.0; sleep 1
$A shell pm grant $PKG android.permission.READ_EXTERNAL_STORAGE 2>/dev/null || true
$A shell "run-as $PKG sh -c 'rm -f shared_prefs/sk_player_background.xml'" 2>/dev/null || true

if [ "$ACTION" = "--setup-bulk" ]; then
  echo "== create 300 bulk files =="
  $A shell "rm -rf $DIR; mkdir -p $DIR; for i in \$(seq 1 300); do n=\$(printf '%03d' \$i); cp $SRC $DIR/p6bulk_\$n.webm; done"
  t0=$(date +%s)
  $A shell "for f in $DIR/*.webm; do am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://\$f >/dev/null 2>&1; done"
  t1=$(date +%s)
  indexed=$($A shell "content query --uri content://media/external/video/media --projection _id:_display_name" 2>/dev/null | grep -c "p6bulk_")
  row bulk-setup "indexed=$indexed scan_s=$((t1-t0))" "source=real_vp9.webm"
fi

echo "== measure $LABEL ($REPS reps) =="
for rep in $(seq 1 "$REPS"); do
  $A shell am force-stop $PKG; sleep 0.7
  $A shell am start -n $ACT >/dev/null 2>&1; sleep 4
  c=$(ui_center "P6Bulk" || true)
  if [ -z "$c" ]; then
    $A shell input swipe 540 1400 540 700 300; sleep 0.8
    c=$(ui_center "P6Bulk" || true)
  fi
  if [ -z "$c" ]; then row "rep-$rep" "P6Bulk not found" "aborted"; continue; fi
  set -- $c; $A shell input swipe "$1" "$2" "$1" "$2" 80 >/dev/null 2>&1; sleep 2.2
  p0=$(pss)
  $A shell dumpsys gfxinfo $PKG reset >/dev/null 2>&1
  ticks0=$(cpu_ticks); t0=$(date +%s%3N)
  for i in 1 2 3 4 5 6 7 8; do $A shell input swipe 540 1500 540 400 180 >/dev/null 2>&1; sleep 0.35; done
  t1=$(date +%s%3N); ticks1=$(cpu_ticks)
  sleep 0.4
  frames=$(gfx_field "Total frames rendered"); janky=$(gfx_field "Janky frames"); pct=$(gfx_pct)
  p50=$(gfx_field "50th percentile"); p90=$(gfx_field "90th percentile")
  p95=$(gfx_field "95th percentile"); p99=$(gfx_field "99th percentile")
  p1=$(pss); dt=$((ticks1-ticks0)); dur=$((t1-t0))
  row "rep-$rep" "frames=${frames:-?} janky=${janky:-?} pct=${pct:-?} p50=${p50:-?} p90=${p90:-?} p95=${p95:-?} p99=${p99:-?} dur=${dur}ms cpu_ticks=$dt" "pss ${p0:-?}->${p1:-?}kB $( [ -n "${FRAMES_EXTRA:-}" ] && echo )"
done

if [ "$ACTION" = "--cleanup-bulk" ]; then
  $A shell "rm -rf $DIR"
  $A shell "content delete --uri content://media/external/video/media --where \"_display_name LIKE 'p6bulk%'\"" >/dev/null 2>&1
  left=$($A shell "content query --uri content://media/external/video/media --projection _id:_display_name" 2>/dev/null | grep -c "p6bulk_")
  row cleanup "remaining_indexed=$left" "bulk removed"
fi
$A shell am force-stop $PKG; sleep 0.5
echo "wrote $TSV"
