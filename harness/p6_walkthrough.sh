#!/usr/bin/env bash
# Release-candidate walkthrough recording: real library -> real file -> player chrome, menus,
# playback tools, HUDs, lock, background audio + notification, PiP round trip.
set -u
cd "$(dirname "$0")"
. ./ui_tap.sh
VID=/home/ubuntu/SK-4.2/artifacts/4.2/video
mkdir -p "$VID"
c(){ $A shell am broadcast -a $PKG.DEBUG --es cmd "$1" >/dev/null 2>&1; sleep "${2:-0.8}"; }

$A shell cmd statusbar collapse >/dev/null 2>&1 || true
$A shell wm size reset >/dev/null 2>&1; $A shell settings put system user_rotation 0; sleep 1.5
$A shell pm grant $PKG android.permission.READ_EXTERNAL_STORAGE 2>/dev/null || true
$A shell "run-as $PKG sh -c 'rm -f shared_prefs/sk_player_background.xml'" 2>/dev/null || true
$A shell am force-stop $PKG; sleep 1
$A shell rm -f /sdcard/p6_walk.mp4
( $A shell screenrecord --time-limit 75 --size 1280x720 --bit-rate 5500000 /sdcard/p6_walk.mp4 >/dev/null 2>&1 ) &
sleep 1.2

# 1. real library (portrait) -> Movies folder -> real 60 s file
$A shell am start -n $PKG/com.skplayer.app.MainActivity >/dev/null 2>&1; sleep 3.5
$A shell input swipe 300 530 300 530 80; sleep 2.2
$A shell input swipe 500 580 500 580 80; sleep 3.8
c hold 1.0
# 2. real dialogs
c "dialog:properties" 1.8; c closedialog 0.5
c "dialog:queue" 1.6; c closedialog 0.5
c "dialog:sleeptimer" 1.6; c closedialog 0.5
c "dialog:videoinfo" 1.8; c closedialog 0.5
c "dialog:decoder" 1.6; c closedialog 0.5
c "dialog:settings" 1.8; c closedialog 0.5
# 3. background audio + MediaStyle notification controls
c "bg:on" 5
$A shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 1.5
$A shell cmd statusbar expand-notifications >/dev/null 2>&1; sleep 2.2
$A shell cmd statusbar collapse >/dev/null 2>&1; sleep 1.0
$A shell am start -n $PKG/com.skplayer.app.ui.player4.Player4Activity >/dev/null 2>&1; sleep 2.5
c "bg:off" 4.5
# 4. landscape chrome, drawer sections, playback tools
$A shell wm size 1920x1080 >/dev/null 2>&1; sleep 3
c hold 1.0
for s in root 0 2 3 4; do c "drawer:$s" 1.4; c closedrawer 0.5; done
c "dialog:soundboost" 1.4; c "boost:4.0" 1.2; c closedialog 0.5
c "dialog:equalizer" 1.5; c "eqpreset:1" 1.0; c closedialog 0.5
c "dialog:substyle" 1.3; c "subcolor:1" 0.9; c closedialog 0.5
c "subcolor:0" 0.4
c "dialog:aspect" 1.3; c closedialog 0.5
c "dialog:speed" 1.3; c closedialog 0.5
# 5. gesture feedback and lock
c "hud:volume" 1.0; c "hud:brightness" 1.0; c "hud:seek" 1.0; c "hud:clear" 0.5
c "lock" 1.2; c "unlock" 0.7
# 6. PiP round trip
c play 0.5
$A shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3.2
$A shell am start -n $PKG/com.skplayer.app.ui.player4.Player4Activity >/dev/null 2>&1; sleep 2.2
$A shell wm size reset >/dev/null 2>&1; sleep 2
wait
$A pull /sdcard/p6_walk.mp4 "$VID/sk-4.2-rc1-walkthrough.mp4" >/dev/null 2>&1
ls -l "$VID/sk-4.2-rc1-walkthrough.mp4" | awk '{print $5}'
