#!/usr/bin/env bash
# Landscape walkthrough of the integrated preview player: chrome, drawer, sound boost, equalizer,
# subtitle style, video info, settings, lock, HUDs, PiP.
set -u
cd "$(dirname "$0")"
. ./ui_tap.sh
ACT=$PKG/com.skplayer.app.ui.player4.Player4Activity
VID=/home/ubuntu/SK-4.2/artifacts/4.2/video
mkdir -p "$VID"

$A shell wm size 1920x1080 >/dev/null 2>&1
sleep 2.5
$A shell am force-stop $PKG; sleep 0.8
$A shell am start -n $ACT --ei demoClip 1 --ez demo true >/dev/null 2>&1
sleep 4.0
$A shell rm -f /sdcard/p4_walk.mp4
( $A shell screenrecord --time-limit 30 --size 1280x720 --bit-rate 5500000 /sdcard/p4_walk.mp4 >/dev/null 2>&1 ) &
sleep 1.2
pcmd hold 1.2
pcmd "drawer:root" 1.4
pcmd "drawer:2" 1.4       # Audio section
pcmd closedrawer 0.6
pcmd "dialog:soundboost" 1.4
pcmd "boost:4.0" 1.3
pcmd "boost:6.0" 1.0
pcmd closedialog 0.6
pcmd "dialog:equalizer" 1.8
pcmd "eqpreset:1" 1.3
pcmd closedialog 0.6
pcmd "dialog:substyle" 1.4
pcmd "subcolor:1" 0.9
pcmd closedialog 0.5
pcmd "seek:6000" 0.8
pcmd "dialog:videoinfo" 1.8
pcmd closedialog 0.6
pcmd "subcolor:0" 0.4
pcmd "dialog:settings" 1.5
pcmd closedialog 0.5
pcmd "hud:volume" 1.0
pcmd "hud:brightness" 1.0
pcmd "hud:clear" 0.5
pcmd "lock" 1.2
pcmd "unlock" 0.6
pcmd play 0.4
$A shell input keyevent KEYCODE_HOME >/dev/null 2>&1
sleep 2.5
$A shell am start -n $ACT --ei demoClip 1 --ez demo true >/dev/null 2>&1
sleep 2.0
pcmd hold 0.8
wait
$A pull /sdcard/p4_walk.mp4 "$VID/sk-4.2-integrated-walkthrough.mp4" >/dev/null 2>&1
ls -l "$VID/sk-4.2-integrated-walkthrough.mp4" | awk '{print $5}'
