#!/usr/bin/env bash
# Short recording of the system file picker routing to the 4.2 player (preview.6).
set -u
cd "$(dirname "$0")"
. ./ui_tap.sh
VID=/home/ubuntu/SK-4.2/artifacts/4.2/video
mkdir -p "$VID"
MAIN=$PKG/com.skplayer.app.MainActivity

$A shell cmd statusbar collapse >/dev/null 2>&1 || true
$A shell wm size reset >/dev/null 2>&1; $A shell settings put system user_rotation 0; sleep 1.5
$A shell pm revoke $PKG android.permission.READ_EXTERNAL_STORAGE 2>/dev/null || true
$A shell am force-stop $PKG; sleep 1
$A shell rm -f /sdcard/p6_picker.mp4
( $A shell screenrecord --time-limit 35 --size 1280x720 --bit-rate 4500000 /sdcard/p6_picker.mp4 >/dev/null 2>&1 ) &
sleep 1.2
$A shell am start -n $MAIN >/dev/null 2>&1; sleep 3.2
$A shell input tap 540 1230; sleep 2.6
python3 pick_doc.py Movies long_60s.mp4 >/tmp/p6_picker.out 2>&1 || true
sleep 5
wait
$A pull /sdcard/p6_picker.mp4 "$VID/sk-4.2-rc1-picker-demo.mp4" >/dev/null 2>&1
$A shell pm grant $PKG android.permission.READ_EXTERNAL_STORAGE 2>/dev/null || true
cat /tmp/p6_picker.out
ls -l "$VID/sk-4.2-rc1-picker-demo.mp4" | awk '{print $5}'
