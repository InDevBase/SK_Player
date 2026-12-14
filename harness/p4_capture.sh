#!/usr/bin/env bash
# Evidence capture for the integrated preview player (com.skplayer.app.preview).
# Uses the same named-node taps as the tests, so every screenshot is a state a user can reach.
set -u
cd "$(dirname "$0")"
. ./ui_tap.sh
OUT=/home/ubuntu/SK-4.2/research/4.2-evidence/p4/screens
mkdir -p "$OUT"
ACT=$PKG/com.skplayer.app.ui.player4.Player4Activity
shot(){ $A exec-out screencap -p > "$OUT/$1.png"; echo "  $1"; }

$A shell wm size 1920x1080 >/dev/null 2>&1
sleep 2.5
$A shell am force-stop $PKG; sleep 0.8
$A shell am start -n $ACT --ei demoClip 1 --ez demo true >/dev/null 2>&1
sleep 4.5
pcmd hold 0.6
shot P01-landscape-chrome

pcmd "dialog:soundboost" 1.0
shot P02-sound-boost
pcmd "boost:4.0" 0.9
shot P03-sound-boost-4db
pcmd closedialog 0.5

pcmd "dialog:equalizer" 1.2
shot P04-equalizer
pcmd closedialog 0.5

pcmd "dialog:videoinfo" 1.0
shot P05-video-info
pcmd closedialog 0.5

pcmd "dialog:substyle" 0.9
shot P06-subtitle-style
pcmd closedialog 0.5

pcmd "seek:6000" 0.5
pcmd "subcolor:1" 0.4
pcmd hold 0.5
shot P07-subtitle-yellow
pcmd "subcolor:0" 0.4

pcmd "drawer:root" 1.0
shot P08-drawer-root
pcmd "drawer:2" 0.9
shot P09-drawer-audio
pcmd closedrawer 0.6

pcmd "dialog:settings" 1.0
shot P10-settings
pcmd closedialog 0.5

pcmd "lock" 0.8
shot P11-locked
pcmd "unlock" 0.6

pcmd "hud:volume" 0.8
shot P12-hud-volume
pcmd "hud:brightness" 0.8
shot P13-hud-brightness
pcmd "hud:clear" 0.5

# PiP through the real user path
pcmd play 0.5
$A shell input keyevent KEYCODE_HOME >/dev/null 2>&1
sleep 2.6
shot P14-pip
$A shell am start -n $ACT --ei demoClip 1 --ez demo true >/dev/null 2>&1
sleep 2.2
shot P15-back-from-pip

# portrait (functional, secondary)
$A shell wm size 1080x1920 >/dev/null 2>&1
sleep 2.5
$A shell am force-stop $PKG; sleep 0.6
$A shell am start -n $ACT --ei demoClip 0 --ez demo true >/dev/null 2>&1
sleep 3.5
pcmd hold 0.5
shot P16-portrait-chrome
pcmd "drawer:root" 0.9
shot P17-portrait-drawer
pcmd closedrawer 0.5

$A shell wm size 1920x1080 >/dev/null 2>&1
echo "captured $(ls "$OUT" | wc -l) screenshots"
