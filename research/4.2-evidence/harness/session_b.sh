#!/usr/bin/env bash
# Session B - MX Player 3.7.1 gesture surface.
# Each gesture is measured: system brightness / stream volume / playback position
# before and after, plus a screenshot taken *during* the gesture (the HUD).
set -u
EV=/home/ubuntu/SK-4.2/research/4.2-evidence
source "$EV/harness/lib.sh"
MAN="$EV/manifest-session-b.tsv"
printf "step\tstatus\tbefore\tafter\tnote\n" > "$MAN"
log() { printf "%s\t%s\t%s\t%s\t%s\n" "$1" "$2" "$3" "$4" "$5" >> "$MAN"; }

brightness() { $ADB shell settings get system screen_brightness 2>/dev/null | tr -d '\r'; }
volume_stream() { $ADB shell "media volume --stream 3 --get" 2>/dev/null | tr -d '\r' | head -3; }
pos_fraction() { # read the seek bar fill from a screenshot, argument = png
  python3 "$EV/harness/probe.py" seek "$1" 141 1542 939 1673 2>/dev/null | head -1
}

# --- reset to a playing player with chrome hidden -------------------------
reset_player >/dev/null && dismiss_resume
$ADB shell input tap 540 960; sleep 0.6   # hide chrome, start playing

# --- B1 brightness: vertical drag on the LEFT half ------------------------
b0=$(brightness)
$ADB shell input swipe 300 1300 300 700 1400 &
sleep 0.7; player_capture "G01-brightness-hud" "left-side vertical drag up, HUD mid-drag" >/dev/null
wait
sleep 0.6
b1=$(brightness)
log "G01-brightness" OK "$b0" "$b1" "left-half vertical swipe 1300->700 over 1.4s"
$ADB exec-out screencap -p > "$EV/screens/G01-brightness-after.png"

# --- B2 volume: vertical drag on the RIGHT half ---------------------------
v0=$(volume_stream)
$ADB shell input swipe 800 1300 800 700 1400 &
sleep 0.7; player_capture "G02-volume-hud" "right-side vertical drag up, HUD mid-drag" >/dev/null
wait
sleep 0.6
v1=$(volume_stream)
log "G02-volume" OK "$v0" "$v1" "right-half vertical swipe 1300->700 over 1.4s"
$ADB exec-out screencap -p > "$EV/screens/G02-volume-after.png"

# --- B3 horizontal seek ---------------------------------------------------
$ADB exec-out screencap -p > /tmp/before-seek.png
p0=$(pos_fraction /tmp/before-seek.png)
$ADB shell input swipe 300 960 850 960 1200 &
sleep 0.6; player_capture "G03-seek-hud" "horizontal drag right, seek HUD mid-drag" >/dev/null
wait
sleep 0.8
$ADB exec-out screencap -p > /tmp/after-seek.png
p1=$(pos_fraction /tmp/after-seek.png)
log "G03-seek" OK "$p0" "$p1" "horizontal swipe x 300->850 (550 px) over 1.2s"

# --- B4 double tap: left third and right third ----------------------------
$ADB exec-out screencap -p > /tmp/dt-before.png
d0=$(pos_fraction /tmp/dt-before.png)
$ADB shell "input tap 200 960; sleep 0.12; input tap 200 960" ; sleep 0.45
player_capture "G04-doubletap-left" "double tap on the left third" >/dev/null
sleep 0.8
$ADB exec-out screencap -p > /tmp/dt-after.png
d1=$(pos_fraction /tmp/dt-after.png)
log "G04-doubletap-left" OK "$d0" "$d1" "two taps at x=200 (left third)"

$ADB shell "input tap 880 960; sleep 0.12; input tap 880 960"; sleep 0.45
player_capture "G05-doubletap-right" "double tap on the right third" >/dev/null
sleep 0.8
$ADB exec-out screencap -p > /tmp/dt-after2.png
d2=$(pos_fraction /tmp/dt-after2.png)
log "G05-doubletap-right" OK "$d1" "$d2" "two taps at x=880 (right third)"

# --- B6 long press (temporary speed) --------------------------------------
$ADB exec-out screencap -p > /tmp/lp-before.png
$ADB shell input swipe 540 960 540 962 1500 &
sleep 0.9; player_capture "G06-longpress-speed" "long press held, temporary speed HUD" >/dev/null
wait
sleep 0.6
$ADB exec-out screencap -p > /tmp/lp-after.png
log "G06-longpress" OK "held" "released" "stationary press 1.5s at the centre"

# --- B7 single tap after gestures: chrome returns -------------------------
$ADB shell input tap 540 960; sleep 0.4
chrome_visible && c=VISIBLE || c=HIDDEN
player_capture "G07-chrome-after-gestures" "chrome state after the gesture sequence" >/dev/null
log "G07-chrome" OK "$c" "-" "single tap after gestures"
cat "$MAN"
