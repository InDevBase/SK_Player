#!/usr/bin/env bash
# preview.5 walkthrough: real library -> real video -> chrome, dialogs, background audio with the
# notification, rename consent, landscape controls, PiP round trip.
set -u
cd "$(dirname "$0")"
. ./ui_tap.sh
PKG=com.skplayer.app.preview
VID=/home/ubuntu/SK-4.2/artifacts/4.2/video
mkdir -p "$VID"
c(){ $A shell am broadcast -a $PKG.DEBUG --es cmd "$1" >/dev/null 2>&1; sleep "${2:-0.8}"; }

$A shell wm size reset >/dev/null 2>&1; sleep 1
$A shell am force-stop $PKG; sleep 1
$A shell rm -f /sdcard/p5_walk.mp4
( $A shell screenrecord --time-limit 40 --size 1280x720 --bit-rate 5500000 /sdcard/p5_walk.mp4 >/dev/null 2>&1 ) &
sleep 1.2

# 1. real library (portrait)
$A shell am start -n $PKG/com.skplayer.app.MainActivity >/dev/null 2>&1; sleep 3.5
$A shell input swipe 275 690 275 690 80; sleep 2.2      # open the Movies folder
$A shell input swipe 525 573 525 573 80; sleep 3.5      # tap a real video
c hold 1.2
# 2. chrome, properties, queue, settings
c "dialog:properties" 1.6; c closedialog 0.5
c "dialog:queue" 1.6; c closedialog 0.5
c "dialog:settings" 1.8; c closedialog 0.5
c "dialog:substyle" 1.2; c closedialog 0.5
# 3. background audio + notification
c "bg:on" 5
$A shell cmd statusbar expand-notifications >/dev/null 2>&1; sleep 2.2
$A shell cmd statusbar collapse >/dev/null 2>&1; sleep 1
c "bg:off" 5
# 4. landscape controls
$A shell wm size 1920x1080 >/dev/null 2>&1; sleep 3
c hold 1.2
c "drawer:root" 1.6; c "drawer:2" 1.6; c closedrawer 0.6
c "dialog:soundboost" 1.4; c "boost:4.0" 1.2; c closedialog 0.5
c "dialog:equalizer" 1.4; c "eqpreset:1" 1.2; c closedialog 0.5
c "dialog:videoinfo" 1.4; c closedialog 0.5
# 5. PiP round trip
c play 0.6
$A shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3.2
$A shell am start -n $PKG/com.skplayer.app.ui.player4.Player4Activity >/dev/null 2>&1; sleep 2.2
$A shell wm size reset >/dev/null 2>&1; sleep 2
wait
$A pull /sdcard/p5_walk.mp4 "$VID/sk-4.2-preview5-walkthrough.mp4" >/dev/null 2>&1
ls -l "$VID/sk-4.2-preview5-walkthrough.mp4" | awk '{print $5}'
