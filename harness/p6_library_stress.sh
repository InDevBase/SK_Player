#!/usr/bin/env bash
# Large-library stress: 300 extra real videos in /sdcard/Movies/P6Bulk, scanned into MediaStore.
# Measures cold library load, folder open, scroll jank, PSS, opening a 300-item queue and cleanup.
# The bulk files are deleted from disk and MediaStore at the end of the run (pass --keep to keep).
set -u
cd "$(dirname "$0")"
. ./ui_tap.sh
OUT=/home/ubuntu/SK-4.2/research/4.2-evidence/p6
mkdir -p "$OUT"
TSV="$OUT/library-stress.tsv"
: > "$TSV"
KEEP="${1:-}"
COUNT=300
SRC=/sdcard/Movies/real_vp9.webm
DIR=/sdcard/Movies/P6Bulk
row(){ printf '%s\t%s\t%s\n' "$1" "$2" "$3" >> "$TSV"; echo "  $1: $2 ($3)"; }
cmd(){ $A shell am broadcast -a $PKG.DEBUG --es cmd "$1" >/dev/null 2>&1; sleep "${2:-0.5}"; }
report(){ $A logcat -c; cmd report 0.7; }
field(){ pfield "$1"; }
pss(){ $A shell dumpsys meminfo $PKG 2>/dev/null | sed -n 's/.*TOTAL PSS: *\([0-9]*\).*/\1/p' | head -1; }
gfx_field(){ $A shell dumpsys gfxinfo $PKG 2>/dev/null | tr -d '\r' | grep -m1 "$1" | grep -oE '[0-9]+(\.[0-9]+)?' | head -1; }
ui_text(){ $A shell uiautomator dump /sdcard/l.xml >/dev/null 2>&1; $A pull /sdcard/l.xml /tmp/l.xml >/dev/null 2>&1; cat /tmp/l.xml 2>/dev/null; }
find_center(){ # text
  python3 - "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
try: root=ET.parse('/tmp/l.xml').getroot()
except Exception: sys.exit(1)
for n in root.iter():
    if n.attrib.get('text')==sys.argv[1]:
        m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.attrib.get('bounds',''))
        if m:
            x1,y1,x2,y2=map(int,m.groups()); print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
sys.exit(1)
PY
}

$A shell cmd statusbar collapse >/dev/null 2>&1 || true
$A shell wm size reset >/dev/null 2>&1; $A shell settings put system user_rotation 0; sleep 1.2
$A shell pm grant $PKG android.permission.READ_EXTERNAL_STORAGE 2>/dev/null || true
$A shell "run-as $PKG sh -c 'rm -f shared_prefs/sk_player_background.xml'" 2>/dev/null || true

echo "== create $COUNT bulk files =="
$A shell "rm -rf $DIR; mkdir -p $DIR; for i in \$(seq 1 $COUNT); do n=\$(printf '%03d' \$i); cp $SRC $DIR/p6bulk_\$n.webm; done"
t0=$(date +%s)
$A shell "for f in $DIR/*.webm; do am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://\$f >/dev/null 2>&1; done"
t1=$(date +%s)
indexed=$($A shell "content query --uri content://media/external/video/media --projection _id:_display_name" 2>/dev/null | grep -c "p6bulk_")
row bulk-created "files=$COUNT indexed=$indexed scan_seconds=$((t1-t0))" "source=real_vp9.webm (12 s each)"
if [ "$indexed" -lt "$COUNT" ]; then
  row bulk-warning "only $indexed of $COUNT indexed" "continuing with the real count"
fi

echo "== cold library load with $((indexed)) extra videos =="
$A shell am force-stop $PKG; sleep 0.8
$A logcat -c
start_ms=$(date +%s%3N)
$A shell am start -n $PKG/com.skplayer.app.MainActivity >/dev/null 2>&1
ready_ms=""
for i in $(seq 1 25); do
  ui_text >/dev/null 2>&1
  if grep -q "p6bulk\|folders\|videos" /tmp/l.xml 2>/dev/null; then ready_ms=$(( $(date +%s%3N) - start_ms )); break; fi
  sleep 0.4
done
row cold-library-load "ready_ms=${ready_ms:-timeout}" "ui tree contains folders/videos"
mem_lib=$(pss)
row library-memory "pss=${mem_lib:-?}kB" "after cold load"

# open the P6Bulk folder (find its row in the UI tree)
ui_text >/dev/null 2>&1
c=$(find_center "P6Bulk" || true)
if [ -z "$c" ]; then
  # scroll a little if the folder row is below the fold
  $A shell input swipe 540 1400 540 700 300; sleep 0.8
  ui_text >/dev/null 2>&1; c=$(find_center "P6Bulk" || true)
fi
if [ -n "$c" ]; then
  set -- $c; $A shell input swipe "$1" "$2" "$1" "$2" 80; sleep 2.5
  ui_text >/dev/null 2>&1
  if grep -q "p6bulk_001" /tmp/l.xml 2>/dev/null; then
    row folder-open "opened P6Bulk" "first row visible"
  else
    row folder-open "opened P6Bulk (first row text not in tree)" "count header may be virtualised"
  fi
else
  row folder-open "P6Bulk row not found" "check folder sort"
fi

echo "== scroll jank =="
$A shell dumpsys gfxinfo $PKG reset >/dev/null 2>&1
for i in $(seq 1 8); do $A shell input swipe 540 1500 540 400 180; sleep 0.35; done
sleep 1
frames=$(gfx_field "Total frames rendered"); janky=$(gfx_field "Janky frames")
jpct=$($A shell dumpsys gfxinfo $PKG 2>/dev/null | tr -d '\r' | grep -m1 "Janky frames" | grep -oE '[0-9]+\.[0-9]+%' | head -1)
row scroll-jank "frames=${frames:-?} janky=${janky:-?} pct=${jpct:-?}" "8 fling swipes over 300 rows"

echo "== open a 300-item folder queue and navigate =="
ui_text >/dev/null 2>&1
# after scrolling, tap the first visible video row by its text (p6bulk_*) or approximate row centre
target=$(python3 - <<'PY'
import xml.etree.ElementTree as ET, re
try: root=ET.parse('/tmp/l.xml').getroot()
except Exception: sys.exit(0)
for n in root.iter():
    t=n.attrib.get('text','')
    if t.startswith('p6bulk_'):
        m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.attrib.get('bounds',''))
        if m:
            x1,y1,x2,y2=map(int,m.groups())
            if y1 > 200 and y2 < 1800: print((x1+x2)//2,(y1+y2)//2); break
PY
)
if [ -n "$target" ]; then
  set -- $target; $A shell input swipe "$1" "$2" "$1" "$2" 80; sleep 4
  report
  clip0=$(field clip); q0=$(field q); playing0=$(field playing)
  cmd "next" 1.2; report
  clip1=$(field clip); q1=$(field q)
  cmd "prev" 1.2; report
  clip2=$(field clip); q2=$(field q)
  mem_play=$(pss)
  if [ "$q0" = "0/$indexed" ] && [ "$q1" != "$q0" ] && [ "$clip2" = "$clip0" ]; then
    row queue-300 "opened q=$q0 queued next/prev ok q=$q1 -> $q2" "playing=$playing0 clip=$clip0 pss=${mem_play:-?}kB"
  else
    row queue-300 "q0=$q0 clip0=$clip0 next=$q1/$clip1 prev=$q2/$clip2" "playing=$playing0 pss=${mem_play:-?}kB"
  fi
  # open the queue dialog with 300 entries and close it
  $A shell dumpsys gfxinfo $PKG reset >/dev/null 2>&1
  cmd "dialog:queue" 1.5
  report
  dlg=$(field dialog)
  qframes=$(gfx_field "Total frames rendered"); qjanky=$(gfx_field "Janky frames")
  cmd closedialog 0.6
  row queue-dialog "dialog=$dlg frames=${qframes:-?} janky=${qjanky:-?}" "Queue dialog over 300 entries"
  crashes=$($A logcat -d -t 600 2>/dev/null | grep -cE "FATAL EXCEPTION|ANR in com.skplayer.app.preview")
  row crash-scan "crashes=$crashes" "during library/queue stress"
else
  row queue-300 "no visible p6bulk_ row to tap" "skipped"
fi

echo "== second cold start =="
$A shell am force-stop $PKG; sleep 0.8
start_ms=$(date +%s%3N)
$A shell am start -n $PKG/com.skplayer.app.MainActivity >/dev/null 2>&1
ready_ms=""
for i in $(seq 1 25); do
  ui_text >/dev/null 2>&1
  if grep -q "p6bulk\|folders\|videos" /tmp/l.xml 2>/dev/null; then ready_ms=$(( $(date +%s%3N) - start_ms )); break; fi
  sleep 0.4
done
row second-cold-load "ready_ms=${ready_ms:-timeout}" "after stress, pss=$(pss)kB"

if [ "$KEEP" != "--keep" ]; then
  $A shell "rm -rf $DIR"
  $A shell "content delete --uri content://media/external/video/media --where \"_display_name LIKE 'p6bulk%'\"" >/dev/null 2>&1
  left=$($A shell "content query --uri content://media/external/video/media --projection _id:_display_name" 2>/dev/null | grep -c "p6bulk_")
  row cleanup "remaining_indexed=$left" "bulk files removed from disk and MediaStore"
fi
$A shell am force-stop $PKG; sleep 0.5
echo "wrote $TSV"
