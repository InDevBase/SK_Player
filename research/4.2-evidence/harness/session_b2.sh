#!/usr/bin/env bash
# Session B2 - gesture probes done properly: long (3 s) swipes so the HUD is
# still up when the hierarchy and the screenshot are taken mid-gesture.
set -u
EV=/home/ubuntu/SK-4.2/research/4.2-evidence
source "$EV/harness/lib.sh"
MAN="$EV/manifest-session-b2.tsv"
printf "step\tstatus\tbefore\tafter\tnote\n" > "$MAN"
bri() { $ADB shell dumpsys window windows 2>/dev/null | grep -A2 "com.mxtech.videoplayer.ad/com.mxtech.videoplayer.ad.ActivityScreen" | grep -o 'sbrt=[0-9.]*' | head -1; }
vol() { $ADB shell dumpsys audio 2>/dev/null | grep -A8 "VOLUME GROUP AUDIO_STREAM_MUSIC" | grep -oE "Current: [0-9]+" | head -1; }
mid() { # name note -> capture mid-gesture
  $ADB exec-out screencap -p > "$EV/screens/$1.png" 2>/dev/null
  $ADB shell dumpsys activity top -a > "$EV/dumpsys/$1.txt" 2>/dev/null
  python3 "$EV/harness/viewparse.py" "$EV/dumpsys/$1.txt" --all > "$EV/trees/$1.viewall.txt" 2>&1
  echo "   mid-capture: $1  HUD: $(grep -cE 'SoundBar|BrightnessBar' "$EV/trees/$1.viewall.txt") rows"
}
reset_player >/dev/null && dismiss_resume; $ADB shell input tap 540 960; sleep 0.8

b0=$(bri); $ADB shell input swipe 300 1400 300 600 3000 & sleep 1.4; mid G11-brightness-hud "left vertical"; wait; sleep 0.8; b1=$(bri)
printf "G11-brightness\tOK\t%s\t%s\tleft-half vertical swipe 1400->600 (3 s)\n" "$b0" "$b1" >> "$MAN"

v0=$(vol); $ADB shell input swipe 800 600 800 1400 3000 & sleep 1.4; mid G12-volume-hud "right vertical"; wait; sleep 0.8; v1=$(vol)
printf "G12-volume\tOK\t%s\t%s\tright-half vertical swipe 600->1400 down (3 s)\n" "$v0" "$v1" >> "$MAN"
cat "$MAN"
