#!/usr/bin/env bash
# Landscape comparison set for the integrated preview player, captured at the same 13 states as
# the MX reference (research/4.2-evidence/land/mx/screens). Same clip (demo_multitrack.mkv),
# same 1920x1080 window.
set -u
cd "$(dirname "$0")"
. ./ui_tap.sh
OUT=/home/ubuntu/SK-4.2/research/4.2-evidence/land/sk5
mkdir -p "$OUT/screens"
ACT=$PKG/com.skplayer.app.ui.player4.Player4Activity
shot(){ $A exec-out screencap -p > "$OUT/screens/$1.png"; echo "  $1"; }
swipe(){ $A shell input swipe "$1" "$2" "$3" "$4" "${5:-300}" >/dev/null 2>&1; sleep "${6:-1.0}"; }

$A shell wm size 1920x1080 >/dev/null 2>&1
sleep 2.5
$A shell am force-stop $PKG; sleep 0.8
$A shell am start -n $ACT --ei clip 1 >/dev/null 2>&1
sleep 4.2

pcmd hold 0.4; shot L01-chrome
pcmd hide 1.6; shot L02-hidden
pcmd hold 0.4; pcmd pause 0.6; shot L03-paused
pcmd play 0.4
swipe 500 767 1500 767 1200 0.6; shot L04-seekbar-drag
pcmd "hud:clear" 0.4
pcmd hold 0.3
swipe 320 700 320 300 900 0.8; shot L05-brightness
pcmd "hud:clear" 0.4
pcmd hold 0.3
swipe 1600 700 1600 300 900 0.8; shot L06-volume
pcmd "hud:clear" 0.4
pcmd hold 0.3
swipe 700 400 1400 400 900 0.9; shot L07-seek-gesture
pcmd "hud:clear" 0.4
pcmd hold 0.4; pcmd lock 0.9; shot L08-locked
pcmd unlock 0.5
pcmd "seek:6000" 0.6; pcmd hold 0.4; shot L09-subtitle
pcmd hide 1.8; shot L09b-subtitle-hidden
pcmd hold 0.4
pcmd "dialog:audio" 1.0; shot L10-audio-track
pcmd closedialog 0.4
pcmd "dialog:aspect" 1.0; shot L11-aspect
pcmd closedialog 0.4
pcmd "drawer:root" 1.0; shot L12-overflow
pcmd closedrawer 0.5
pcmd "dialog:zoom" 1.0; shot L13-zoom
pcmd closedialog 0.5
pcmd hold 0.4
echo "captured $(ls "$OUT/screens" | wc -l) frames in $OUT/screens"
