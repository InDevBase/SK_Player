#!/usr/bin/env bash
# Fresh screenshot + dumpsys evidence for the preview.6 / release-candidate build.
# Every screen is reached through the app's own controls or its debug bridge (the bridge only
# replaces multi-finger gestures and exact dialog states for capture).
set -u
cd "$(dirname "$0")"
. ./ui_tap.sh
OUT=/home/ubuntu/SK-4.2/research/4.2-evidence/p6/screens
mkdir -p "$OUT"
ACT=$PKG/com.skplayer.app.ui.player4.Player4Activity
MAIN=$PKG/com.skplayer.app.MainActivity
shot(){ $A exec-out screencap -p > "$OUT/$1.png"; echo "  $1"; }
c(){ $A shell am broadcast -a $PKG.DEBUG --es cmd "$1" >/dev/null 2>&1; sleep "${2:-0.8}"; }

$A shell cmd statusbar collapse >/dev/null 2>&1 || true
$A shell wm size reset >/dev/null 2>&1; $A shell settings put system user_rotation 0; sleep 1.5
$A shell pm grant $PKG android.permission.READ_EXTERNAL_STORAGE 2>/dev/null || true
$A shell "run-as $PKG sh -c 'rm -f shared_prefs/sk_player_background.xml'" 2>/dev/null || true

# ---- library + permission screen + system picker (portrait) ----
$A shell am force-stop $PKG; sleep 0.8
$A shell am start -n $MAIN >/dev/null 2>&1; sleep 4
shot "01-library-portrait"

$A shell pm revoke $PKG android.permission.READ_EXTERNAL_STORAGE 2>/dev/null || true
$A shell am force-stop $PKG; sleep 0.8
$A shell am start -n $MAIN >/dev/null 2>&1; sleep 3
shot "02-permission-screen"
# open the system picker from the permission screen and capture DocumentsUI
$A shell input tap 540 1230; sleep 2.5
shot "03-system-picker"
$A shell input keyevent KEYCODE_BACK; sleep 1.2
$A shell input keyevent KEYCODE_BACK; sleep 1.0
$A shell pm grant $PKG android.permission.READ_EXTERNAL_STORAGE 2>/dev/null || true
$A shell am force-stop $PKG; sleep 0.8

# ---- landscape real-media player + every dialog/menu ----
$A shell wm size 1920x1080 >/dev/null 2>&1; sleep 2.5
$A shell am start -n $ACT --es uri "content://media/external/video/media/53" --es title "long_60s.mp4" >/dev/null 2>&1
sleep 4.5
c hold 0.6
shot "04-landscape-real-player"
c "seek:6000" 0.8
shot "05-landscape-seek"
c "dialog:properties" 1.0
shot "06-dialog-properties"
c closedialog 0.5
c "dialog:queue" 1.0
shot "07-dialog-queue"
c closedialog 0.5
c "dialog:sleeptimer" 1.0
shot "08-dialog-sleep-timer"
c closedialog 0.5
c "dialog:videoinfo" 1.0
shot "09-dialog-video-info"
c closedialog 0.5
c "dialog:decoder" 1.0
shot "10-dialog-decoder"
c closedialog 0.5
c "dialog:settings" 1.2
shot "11-dialog-settings"
c closedialog 0.5
for s in root 0 1 2 3 4; do
  c "drawer:$s" 0.9
  shot "12-drawer-$s"
  c closedrawer 0.5
done
c "dialog:soundboost" 1.0
c "boost:4.0" 0.9
shot "13-dialog-sound-boost"
c closedialog 0.5
c "dialog:equalizer" 1.2
c "eqpreset:1" 0.9
shot "14-dialog-equalizer"
c closedialog 0.5
c "dialog:substyle" 1.0
shot "15-dialog-subtitle-style"
c closedialog 0.5
c "dialog:subtitlepanel" 1.0
shot "16-dialog-subtitle-panel"
c closedialog 0.5
c "dialog:aspect" 1.0
shot "17-dialog-aspect"
c closedialog 0.5
c "dialog:zoom" 1.0
shot "18-dialog-zoom"
c closedialog 0.5
c "dialog:speed" 1.0
shot "19-dialog-speed"
c closedialog 0.5
c "dialog:subsync" 1.0
shot "20-dialog-subtitle-sync"
c closedialog 0.5
c "dialog:avsync" 1.0
shot "21-dialog-av-sync"
c closedialog 0.5
c "dialog:abrepeat" 1.0
shot "22-dialog-ab-repeat"
c closedialog 0.5
c "dialog:rename" 1.0
shot "23-dialog-rename"
c closedialog 0.5
c "dialog:audio" 1.0
shot "24-dialog-audio-track"
c closedialog 0.5
c "dialog:subtitle" 1.0
shot "25-dialog-subtitle-track"
c closedialog 0.5
c "hud:volume" 0.9
shot "26-hud-volume"
c "hud:brightness" 0.9
shot "27-hud-brightness"
c "hud:seek" 0.9
shot "28-hud-seek"
c "hud:clear" 0.5
c "lock" 0.9
shot "29-locked"
c "unlock" 0.6
# Sound Boost + Equalizer attached: capture the audio mixer evidence
$A shell dumpsys media.audio_flinger > /home/ubuntu/SK-4.2/research/4.2-evidence/p6/audio_flinger.txt 2>/dev/null || true

# PiP through the user path (Android 11 home path)
c hold 0.3
c play 0.6
$A shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
shot "30-pip"
$A shell am start -n $ACT >/dev/null 2>&1; sleep 2.5
shot "31-back-from-pip"

# ---- background audio + MediaStyle notification with 4 actions ----
c "bg:on" 5
c hold 0.4
$A shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 1.5
$A shell cmd statusbar expand-notifications >/dev/null 2>&1; sleep 1.5
shot "32-background-notification"
$A shell cmd statusbar collapse >/dev/null 2>&1; sleep 0.8
# leave background audio off for the next runs
$A shell am start -n $ACT --es uri "content://media/external/video/media/53" --es title "long_60s.mp4" >/dev/null 2>&1; sleep 2.5
c "bg:off" 4

# ---- portrait player ----
$A shell wm size reset >/dev/null 2>&1; sleep 2.5
$A shell am force-stop $PKG; sleep 0.8
$A shell am start -n $ACT --es uri "content://media/external/video/media/53" --es title "long_60s.mp4" >/dev/null 2>&1
sleep 4; c hold 0.5
shot "33-portrait-player"
c "drawer:root" 0.9
shot "34-portrait-drawer"
c closedrawer 0.5

# ---- crash / ANR scan ----
$A shell wm size 1920x1080 >/dev/null 2>&1
{
  echo "== crash scan $(date -u +%Y-%m-%dT%H:%M:%SZ) =="
  $A logcat -d -v time 2>/dev/null | grep -E "FATAL EXCEPTION|ANR in com.skplayer.app.preview" | tail -40
  echo "== process state =="
  $A shell "dumpsys activity activities | grep -m1 mResumedActivity"
} > /home/ubuntu/SK-4.2/research/4.2-evidence/p6/crash-scan.txt
echo "captured $(ls "$OUT" | wc -l) screenshots"
