#!/usr/bin/env bash
# Evidence capture for the feature round: PiP, Sound Boost, Equalizer, subtitle style,
# video information, and a landscape walkthrough recording.
set -u
A="adb -s localhost:5555"
P=com.skplayer.demo42
EV=/home/ubuntu/SK-4.2/research/4.2-evidence/features
mkdir -p "$EV/screens" "$EV/notes"
c(){ $A shell am broadcast -a $P.DEBUG --es cmd "$1" >/dev/null 2>&1; sleep "${2:-0.5}"; }
shot(){ $A exec-out screencap -p > "$EV/screens/$1.png"; echo "  $1"; }

$A shell wm size 1920x1080 >/dev/null 2>&1
$A shell am force-stop $P; sleep 0.8
$A shell am start -n $P/.MainActivity --ei clip 1 >/dev/null 2>&1
sleep 3.5
c hold 0.6

# --- sound boost -----------------------------------------------------------------
c "dialog:soundboost" 0.9
shot F01-soundboost-off
c "boost:4.0" 0.9
shot F02-soundboost-4db
$A logcat -c; c report 0.6
$A logcat -d -s SKSTATE | grep -o "boostDb=[0-9.]* readBack=[0-9.]*" > "$EV/notes/boost-report.txt"
c closedialog 0.5

# --- equalizer -------------------------------------------------------------------
c "dialog:equalizer" 1.0
shot F03-equalizer
$A shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; $A pull /sdcard/u.xml "$EV/notes/equalizer.xml" >/dev/null 2>&1
c closedialog 0.5

# --- subtitle style --------------------------------------------------------------
c "dialog:substyle" 0.8
shot F04-subtitle-style
c closedialog 0.4
c "subcolor:1" 0.3
c "seek:6000" 0.9
c hold 0.4
shot F05-subtitle-yellow
c "subcolor:0" 0.3

# --- video information -----------------------------------------------------------
c "dialog:videoinfo" 0.9
shot F06-video-info
$A shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; $A pull /sdcard/u.xml "$EV/notes/videoinfo.xml" >/dev/null 2>&1
c closedialog 0.5

# --- audio drawer section (discoverability of Sound Boost) -----------------------
c "drawer:2" 0.9
shot F07-drawer-audio
c closedrawer 0.4

# --- PiP --------------------------------------------------------------------------
c "boost:0" 0.3
c play 0.4
$A shell rm -f /sdcard/pip_demo.mp4
( $A shell screenrecord --time-limit 12 --size 1280x720 --bit-rate 5000000 /sdcard/pip_demo.mp4 >/dev/null 2>&1 ) &
sleep 1.2
c pip 2.0
shot F08-pip-window
$A shell dumpsys activity activities 2>/dev/null | grep -m1 "mode=pinned" > "$EV/notes/pip-stack.txt"
c "pip-toggle" 1.2
shot F09-pip-paused
c "pip-toggle" 0.8
$A shell am start -n $P/.MainActivity --ei clip 1 >/dev/null 2>&1
sleep 2.0
shot F10-returned-fullscreen
c hold 0.4
wait
$A pull /sdcard/pip_demo.mp4 /home/ubuntu/SK-4.2/artifacts/4.2/video/pip-demo.mp4 >/dev/null 2>&1

echo "captured $(ls "$EV/screens" | wc -l) screenshots"
