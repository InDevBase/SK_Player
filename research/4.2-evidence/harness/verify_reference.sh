#!/usr/bin/env bash
# Re-verification pass (audit round): re-measure the three claims the 4.2 docs
# rest on, and store the RAW evidence next to the numbers this time.
#   - auto-hide delay while playing, and no hide while paused
#   - horizontal seek mapping (full width == 60 s, duration independent)
#   - the vertical gesture attempt (brightness / volume)
# Every number written to notes/verify-*.txt is printed by the device, not by me.
set -u
EV=/home/ubuntu/SK-4.2/research/4.2-evidence
source "$EV/harness/lib.sh"
OUT="$EV/notes"
mkdir -p "$OUT"

pos_text() {
  $ADB shell rm -f /sdcard/u.xml >/dev/null 2>&1
  $ADB shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1
  $ADB pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1
  grep -oE 'text="[0-9]{2}:[0-9]{2}"' /tmp/u.xml | head -2 | tr '\n' ' '
}

open_fixture_lib() { # folder file
  $ADB shell am force-stop com.mxtech.videoplayer.ad >/dev/null 2>&1
  $ADB shell am start -W -n com.mxtech.videoplayer.ad/com.mxtech.videoplayer.ad.ActivityWelcomeMX >/dev/null 2>&1
  sleep 3
  tap_by_text "$1" >/dev/null 2>&1; sleep 1.4
  tap_by_text "$2" >/dev/null 2>&1; sleep 2.2
  dismiss_resume >/dev/null 2>&1
  ensure_chrome
}

{
  echo "verify run: $(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "device: $($ADB shell getprop ro.build.version.release) / $($ADB shell getprop ro.product.cpu.abi) / $($ADB shell wm size | tr -d '\r')"
  echo "mx: $($ADB shell dumpsys package com.mxtech.videoplayer.ad | grep -m1 versionName)"
} > "$OUT/verify-device.txt"

# ---- V1 auto-hide, playing ------------------------------------------------
open_fixture_lib SKFixtures long_feature
{
  echo "# auto-hide while playing: device-side sampling loop, no adb round trip"
  for run in 1 2 3; do
    $ADB shell 'input tap 540 960; sleep 0.15; T0=$(date +%s%3N);
      for i in $(seq 1 45); do
        S=$(dumpsys activity top -a | grep -m1 "ScreenToolbar{" | sed "s/.*{\([0-9a-f]*\) \([A-Z.]\{2\}\).*/\2/");
        N=$(date +%s%3N); echo "$((N-T0)) $S"; done' 2>/dev/null \
      | awk -v r=$run 'prev=="V." && $2=="G." {printf "run %d: last VISIBLE at %d ms, first GONE at %d ms\n", r, pt, $1; done=1; exit} {if($2=="V.") pt=$1; prev=$2} END{if(!done) print "run " r ": never hidden in the window"}'
  done
  echo
  echo "# paused: same loop, after tapping playpause"
} > "$OUT/verify-autohide.txt"
ensure_chrome; $ADB shell input tap 539 1733 >/dev/null; sleep 0.8
$ADB shell 'T0=$(date +%s%3N); V=0; G=0; for i in $(seq 1 45); do
    S=$(dumpsys activity top -a | grep -m1 "ScreenToolbar{" | sed "s/.*{\([0-9a-f]*\) \([A-Z.]\{2\}\).*/\2/");
    N=$(date +%s%3N); echo "$((N-T0)) $S"; done' 2>/dev/null \
  | awk '{if($2=="V.")V++; else G++} END{printf "paused: %d VISIBLE, %d GONE out of %d samples\n", V, G, V+G}' >> "$OUT/verify-autohide.txt"

# ---- V2 seek mapping ------------------------------------------------------
{
  echo "# horizontal seek: paused, posText read from the accessibility tree"
  for pair in "long_feature:1200" "feature_small:90"; do
    f="${pair%%:*}"; open_fixture_lib SKFixtures "$f"
    ensure_chrome; $ADB shell input tap 539 1733 >/dev/null; sleep 0.7
    b=$(pos_text)
    $ADB shell input swipe 100 960 1000 960 2500; sleep 1.0
    a=$(pos_text)
    $ADB shell input swipe 1000 960 100 960 2500; sleep 1.0
    c=$(pos_text)
    printf "%s (declared duration %ss): before=%s after +900px=%s after -900px=%s\n" "$f" "${pair##*:}" "$b" "$a" "$c"
  done
  echo
  echo "mapping: 900 px of a 1080 px surface = 5/6 of the window"
} > "$OUT/verify-seek.txt"

# ---- V3 the vertical gestures --------------------------------------------
{
  echo "# vertical gestures: window brightness (sbrt) and STREAM_MUSIC index"
  sbrt() { $ADB shell dumpsys window 2>/dev/null | grep -o "sbrt=[0-9.]*" | head -1; }
  voli() { $ADB shell dumpsys audio 2>/dev/null | grep -A4 "VOLUME GROUP AUDIO_STREAM_MUSIC" | grep -oE "\(default\): [0-9]+" | head -1; }
  echo "start: $(sbrt) vol=$(voli)"
  $ADB shell input swipe 250 1500 250 400 2500; sleep 1.2; echo "after left-third drag up:   $(sbrt) vol=$(voli)"
  $ADB shell input swipe 250 400 250 1500 2500; sleep 1.2; echo "after left-third drag down: $(sbrt) vol=$(voli)"
  $ADB shell input swipe 850 1500 850 400 2500; sleep 1.2; echo "after right-third drag up:  $(sbrt) vol=$(voli)"
  echo "# HUD views in the hierarchy right after a drag:"
  $ADB shell dumpsys activity top -a 2>/dev/null | grep -E "SoundBar\{|BrightnessBar\{" | sed 's/^ *//'
} > "$OUT/verify-vertical-gestures.txt"

# ---- V4 fresh reference frames for the comparison -------------------------
open_fixture_lib SKFixtures long_feature
ensure_chrome; sleep 0.2
player_capture R01-portrait-chrome "re-verified portrait chrome (audit round)" >/dev/null
ensure_chrome; adb -s localhost:5555 shell input tap 539 1733 >/dev/null; sleep 0.5
player_capture R02-portrait-paused "re-verified portrait, paused (chrome stays)" >/dev/null
$ADB shell input tap 1027 136; sleep 0.7
player_capture R03-drawer "re-verified drawer" >/dev/null

$ADB shell wm size 1920x1080 >/dev/null; sleep 2
open_fixture_lib SKFixtures long_feature
ensure_chrome; sleep 0.2
player_capture R04-landscape-chrome "re-verified landscape (1920x1080 logical display)" >/dev/null

$ADB shell wm size reset >/dev/null; sleep 1

echo "--- results ---"
cat "$OUT/verify-autohide.txt" "$OUT/verify-seek.txt" "$OUT/verify-vertical-gestures.txt"
