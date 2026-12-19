#!/usr/bin/env bash
# Comparable performance workload for the integrated 4.2 player (develop/4.2, preview build).
#
# Runs the same real-UI interaction burst, idle playback and background-playback CPU sample on
# whatever preview APK is installed. Usage: harness/p6_perf.sh <label>
# Numbers land in research/4.2-evidence/p6/perf-<label>.tsv.
set -u
. "$(dirname "$0")/ui_tap.sh"
OUT=/home/ubuntu/SK-4.2/research/4.2-evidence/p6
mkdir -p "$OUT"
LABEL="${1:-run}"
TSV="$OUT/perf-$LABEL.tsv"
: > "$TSV"
ACT=$PKG/com.skplayer.app.ui.player4.Player4Activity

row(){ printf '%s\t%s\t%s\n' "$1" "$2" "$3" >> "$TSV"; echo "  $1: $2 ($3)"; }
cmd(){ $A shell am broadcast -a $PKG.DEBUG --es cmd "$1" >/dev/null 2>&1; sleep "${2:-0.5}"; }
report(){ $A logcat -c; cmd report 0.7; }
field(){ pfield "$1"; }
posnow(){ local v; v=$(pfield livePos); [ -z "$v" ] && v=$(pfield pos); echo "$v"; }
tap(){ $A shell input swipe "$1" "$2" "$1" "$2" "${4:-80}" >/dev/null 2>&1; sleep "${3:-0.35}"; }

# geometry for the burst: real window size, measured in the player's own hit-test log
geo(){
  local sz
  sz=$($A shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | tr -d '\r')
  SW=${sz%x*}; SH=${sz#*x}
  local line=""
  for _ in 1 2 3; do
    $A logcat -c
    tap $((SW/2)) $((SH/2)) 0.4
    line=$($A logcat -d -s SKTAP | grep "resolve" | tail -1)
    H=$(echo "$line" | sed -n 's/.*h=\([0-9]*\).*/\1/p')
    B=$(echo "$line" | sed -n 's/.*bandTop=\([0-9]*\).*/\1/p')
    WW=$(echo "$line" | sed -n 's/.* w=\([0-9]*\).*/\1/p')
    [ -n "$H" ] && [ "$H" = "$SH" ] && break
  done
  [ -z "$H" ] && H=$SH
  [ -z "$B" ] && B=$((H-252))
  [ -z "${WW:-}" ] && WW=$SW
  W=$WW
  PLAY_Y=$((B+190))
  SEEK_Y=$((B+65))
  TOP_Y=63
  OVF_X=$((W-63))
  LOCK_X=98
}

gfx_field(){ $A shell dumpsys gfxinfo $PKG 2>/dev/null | tr -d '\r' | grep -m1 "$1" | grep -oE '[0-9]+(\.[0-9]+)?' | head -1; }
gfx_pct(){ $A shell dumpsys gfxinfo $PKG 2>/dev/null | tr -d '\r' | grep -m1 "Janky frames" | grep -oE '[0-9]+\.[0-9]+%' | head -1; }
pss(){ $A shell dumpsys meminfo $PKG 2>/dev/null | sed -n 's/.*TOTAL PSS: *\([0-9]*\).*/\1/p' | head -1; }
cpu_ticks(){ local pid; pid=$($A shell pidof $PKG 2>/dev/null | tr -d '\r' | awk '{print $1}'); [ -z "$pid" ] && { echo 0; return; }; $A shell "cat /proc/$pid/stat 2>/dev/null" | awk '{print $14+$15}'; }

# ---- 0. clean, landscape, background audio off ----
$A shell wm size 1920x1080 >/dev/null 2>&1; sleep 1.5
$A shell am force-stop $PKG; sleep 0.8
$A shell am start -n $PKG/com.skplayer.app.MainActivity >/dev/null 2>&1; sleep 2.5
cmd "bg:off" 2.5 || true
$A shell am force-stop $PKG; sleep 0.8

# ---- 1. real 60 s clip, real-UI interaction burst ----
$A shell am start -n $ACT --es uri "content://media/external/video/media/53" --es title "long_60s.mp4" >/dev/null 2>&1
sleep 5
geo
cmd hold 0.4
report
playing=$(field playing); clip=$(field clip); dur=$(field dur)
row launch "playing=$playing clip=$clip dur=$dur" "geometry h=$H w=$W bandTop=$B"
cmd "seek:2000" 0.8
# chrome held up for a deterministic geometry probe, then released: the burst itself is real taps
cmd release 0.4
cmd hide 0.5
sleep 0.5
$A shell dumpsys gfxinfo $PKG reset >/dev/null 2>&1
t_burst0=$(date +%s)
for cycle in 1 2 3; do
  tap $((W/2)) $((H/2)) 0.25                      # show chrome (tap on the video surface)
  tap "$OVF_X" "$TOP_Y" 0.25                      # open overflow drawer
  tap 300 $((H/2)) 0.25                           # close drawer via scrim
  tap 500 "$SEEK_Y" 0.25                          # seek bar tap (left)
  tap 1200 "$SEEK_Y" 0.25                         # seek bar tap (middle-right)
  tap 1500 "$SEEK_Y" 0.25                         # seek bar tap (right)
  tap $((W/2)) "$PLAY_Y" 0.25                     # pause
  tap $((W/2)) "$PLAY_Y" 0.25                     # play
  tap "$LOCK_X" "$PLAY_Y" 0.25                    # lock
  tap "$LOCK_X" "$PLAY_Y" 0.25                    # unlock chip sits in the lock slot
  tap $((W/2)) $((H/2)) 0.25                      # hide chrome again
done
t_burst1=$(date +%s)
report
total_frames=$(gfx_field "Total frames rendered")
janky=$(gfx_field "Janky frames")
janky_pct=$(gfx_pct)
p50=$(gfx_field "50th percentile")
p90=$(gfx_field "90th percentile")
row burst "frames=$total_frames janky=$janky pct=$janky_pct p50=$p50 p90=$p90 dur=$((t_burst1-t_burst0))s" "playing=$(field playing) livePos=$(posnow) dialog=$(field dialog) locked=$(field locked)"

# ---- 2. idle screen-on, chrome hidden, playing ----
cmd play 0.4; cmd hide 0.4
sleep 2
$A shell dumpsys gfxinfo $PKG reset >/dev/null 2>&1
sleep 10
frames_hidden=$(gfx_field "Total frames rendered")
row idle-chrome-hidden "frames=${frames_hidden:-?}" "10s playing livePos=$(posnow)"

# ---- 2b. UI-only burst while paused (isolates Compose from software video decode) ----
cmd pause 0.5
cmd "seek:1000" 0.5
cmd hide 0.4
sleep 1
$A shell dumpsys gfxinfo $PKG reset >/dev/null 2>&1
t_ui0=$(date +%s)
for cycle in 1 2 3; do
  tap $((W/2)) $((H/2)) 0.25
  tap "$OVF_X" "$TOP_Y" 0.25
  tap 300 $((H/2)) 0.25
  tap 500 "$SEEK_Y" 0.25
  tap 1200 "$SEEK_Y" 0.25
  tap 1500 "$SEEK_Y" 0.25
  tap "$LOCK_X" "$PLAY_Y" 0.25
  tap "$LOCK_X" "$PLAY_Y" 0.25
  tap $((W/2)) $((H/2)) 0.25
done
t_ui1=$(date +%s)
ui_frames=$(gfx_field "Total frames rendered")
ui_janky=$(gfx_field "Janky frames")
ui_pct=$(gfx_pct)
ui_p50=$(gfx_field "50th percentile")
ui_p90=$(gfx_field "90th percentile")
row ui-burst-paused "frames=$ui_frames janky=$ui_janky pct=$ui_pct p50=$ui_p50 p90=$ui_p90 dur=$((t_ui1-t_ui0))s" "paused=true"

# ---- 3. background audio, screen on launcher, 30 s CPU sample ----
cmd "bg:on" 5.0
report
owner=$(field owner)
cmd "seek:2000" 0.7
cmd play 0.6
$A shell input keyevent KEYCODE_HOME >/dev/null 2>&1
sleep 2
report
bg_pos0=$(posnow)
pid0=$($A shell pidof $PKG | tr -d '\r' | awk '{print $1}')
ticks0=$(cpu_ticks)
sleep 30
ticks1=$(cpu_ticks)
report
bg_pos1=$(posnow)
notif=$($A shell dumpsys notification --noredact 2>/dev/null | grep -c "id=4201")
mem_bg=$(pss)
dt=$((ticks1-ticks0))
row background-30s "cpu_ticks=$dt frames=0 pss=${mem_bg:-?}kB" "owner=$owner pos=$bg_pos0->$bg_pos1 notif=$notif playing=$(field playing)"
row background-cpu_percent "$(python3 -c "print(round(($dt)/100/30*100,2))")" "30s process CPU % of one core"

# ---- 4. notification Pause via the real shade ----
$A shell cmd statusbar expand-notifications >/dev/null 2>&1; sleep 1.2
$A shell uiautomator dump /sdcard/notif.xml >/dev/null 2>&1
$A pull /sdcard/notif.xml /tmp/notif.xml >/dev/null 2>&1
NRES=$(python3 - <<'PY'
import re
try:
    x=open('/tmp/notif.xml').read()
except Exception:
    print('none'); raise SystemExit
for label in ('Pause','Play'):
    for m in re.finditer(r'content-desc="'+label+r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x):
        x1,y1,x2,y2=map(int,m.groups()); print(label,(x1+x2)//2,(y1+y2)//2); raise SystemExit
print('none')
PY
)
row notif-action-node "$NRES" "notification shade"
if [ "${NRES%% *}" = "Pause" ] || [ "${NRES%% *}" = "Play" ]; then
  set -- $NRES
  tap "$2" "$3" 1.2
  $A shell input keyevent KEYCODE_HOME >/dev/null 2>&1
  report
  row notif-action-tap "playing=$(field playing)" "via real shade action $1"
  # Paused in the background: no decode work, so this isolates the app's own ticker/Compose CPU.
  sleep 1
  pticks0=$(cpu_ticks)
  sleep 20
  pticks1=$(cpu_ticks)
  pdt=$((pticks1-pticks0))
  row background-paused-cpu_percent "$(python3 -c "print(round(($pdt)/100/20*100,2))")" "20s process CPU % of one core while paused in background (paused_ticks=$pdt)"
fi

# ---- 5. cleanup ----
$A shell cmd statusbar collapse >/dev/null 2>&1 || true
$A shell am force-stop $PKG; sleep 0.6
# Leave the app in its default (background audio off) state for the next suite.
$A shell "run-as $PKG sh -c 'rm -f shared_prefs/sk_player_background.xml'" 2>/dev/null || true
echo "wrote $TSV"
