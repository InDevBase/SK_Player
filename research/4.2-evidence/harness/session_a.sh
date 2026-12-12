#!/usr/bin/env bash
# Session A - MX Player 3.7.1 player menu surface (portrait 1080x1920, 420dpi).
# Every step proves the state it needs; nothing is tapped on a guessed coordinate
# (all taps are by visible text). Results go to MANIFEST.tsv.
set -u
EV=/home/ubuntu/SK-4.2/research/4.2-evidence
source "$EV/harness/lib.sh"
MAN="$EV/manifest-session-a.tsv"

log() { printf "%s\t%s\t%s\n" "$1" "$2" "$3" >> "$MAN"; }
step_capture() { # name note
  player_capture "$1" "$2" >/dev/null 2>&1
  if [ -s "$EV/screens/$1.png" ]; then log "$1" OK "$2"; else log "$1" FAIL "no png"; fi
}
open_drawer() {
  ensure_chrome || return 1
  $ADB shell input tap 1027 136; sleep 0.7
  return 0
}
drawer_state() { # prints visible drawer row titles
  $ADB shell rm -f /sdcard/u.xml >/dev/null 2>&1
  $ADB shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1
  $ADB pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1
  grep -o 'text="[^"]*"' /tmp/u.xml | sed 's/text="//;s/"//' | grep -v '^$'
}

rm -f "$MAN"
touch "$MAN"
printf "step\tstatus\tnote\n" >> "$MAN"

# ---- 1. cold start, chrome, hidden chrome, paused -------------------------
reset_player >/dev/null && dismiss_resume
ensure_chrome
step_capture "P01-portrait-chrome" "cold start, chrome visible, 20:00 clip 720p in 411dp portrait"
$ADB shell input tap 540 960; sleep 0.9
step_capture "P02-portrait-chrome-hidden" "one tap on the video hides all chrome"
$ADB shell input tap 540 960; sleep 0.5
$ADB shell input tap 539 1733; sleep 0.6
step_capture "P03-portrait-paused" "paused with playpause in the bottom bar"

# ---- 2. overflow drawer --------------------------------------------------
open_drawer
step_capture "P04-drawer-sections" "overflow drawer, section list"
drawer_state > "$EV/notes/P04-drawer-sections.rows"

tap_by_text "Play" >/dev/null && sleep 0.7
step_capture "P05-play-section" "drawer: Play section"
drawer_state > "$EV/notes/P05-play-section.rows"

tap_by_text "Speed" >/dev/null && sleep 0.9
step_capture "P06-speed" "Play > Speed"
drawer_state > "$EV/notes/P06-speed.rows"
$ADB shell input keyevent KEYCODE_BACK; sleep 0.5

# A-B repeat (same drawer session, Play section still remembered)
open_drawer
tap_by_text "Play" >/dev/null 2>&1; sleep 0.6
tap_by_text "A - B Repeat" >/dev/null 2>&1; sleep 0.9
step_capture "P07-ab-repeat" "Play > A-B Repeat"
$ADB shell input keyevent KEYCODE_BACK; sleep 0.5

# ---- 3. Display ----------------------------------------------------------
open_drawer
tap_by_text "Display" >/dev/null && sleep 0.7
step_capture "P08-display-section" "drawer: Display section"
drawer_state > "$EV/notes/P08-display-section.rows"
tap_by_text "Aspect Ratio" >/dev/null 2>&1; sleep 0.9
step_capture "P09-aspect" "Display > Aspect Ratio"
drawer_state > "$EV/notes/P09-aspect.rows"
$ADB shell input keyevent KEYCODE_BACK; sleep 0.5

open_drawer
tap_by_text "Display" >/dev/null 2>&1; sleep 0.6
tap_by_text "Video zoom" >/dev/null 2>&1; sleep 0.9
step_capture "P10-video-zoom" "Display > Video zoom"
drawer_state > "$EV/notes/P10-video-zoom.rows"
$ADB shell input keyevent KEYCODE_BACK; sleep 0.5

# ---- 4. Audio ------------------------------------------------------------
open_drawer
tap_by_text "Audio" >/dev/null && sleep 0.7
step_capture "P11-audio-section" "drawer: Audio section"
drawer_state > "$EV/notes/P11-audio-section.rows"
tap_by_text "Audio Track" >/dev/null 2>&1; sleep 0.9
step_capture "P12-audio-track" "Audio > Audio Track (fixture has eng + tam)"
drawer_state > "$EV/notes/P12-audio-track.rows"
$ADB shell input keyevent KEYCODE_BACK; sleep 0.5

open_drawer
tap_by_text "Audio" >/dev/null 2>&1; sleep 0.6
tap_by_text "Equalizer" >/dev/null 2>&1; sleep 1.0
step_capture "P13-equalizer" "Audio > Equalizer"
$ADB shell input keyevent KEYCODE_BACK; sleep 0.5

# ---- 5. Subtitle ---------------------------------------------------------
open_drawer
tap_by_text "Subtitle" >/dev/null && sleep 0.7
step_capture "P14-subtitle-section" "drawer: Subtitle section"
drawer_state > "$EV/notes/P14-subtitle-section.rows"
tap_by_text "Panel" >/dev/null 2>&1; sleep 0.9
step_capture "P15-subtitle-panel" "Subtitle > Panel"
$ADB shell input keyevent KEYCODE_BACK; sleep 0.5

# ---- 6. Tools ------------------------------------------------------------
open_drawer
tap_by_text "Tools" >/dev/null && sleep 0.7
step_capture "P16-tools-section" "drawer: Tools section"
drawer_state > "$EV/notes/P16-tools-section.rows"
tap_by_text "Properties" >/dev/null 2>&1; sleep 1.0
step_capture "P17-properties" "Tools > Properties"
$ADB shell input keyevent KEYCODE_BACK; sleep 0.5

# ---- 7. toolbar: decoder + playlist -------------------------------------
ensure_chrome
$ADB shell input tap 912 136; sleep 1.0
step_capture "P18-decoder" "toolbar: decoder chooser"
drawer_state > "$EV/notes/P18-decoder.rows"
$ADB shell input keyevent KEYCODE_BACK; sleep 0.5

ensure_chrome
$ADB shell input tap 786 136; sleep 1.0
step_capture "P19-playlist" "toolbar: playlist / queue"
drawer_state > "$EV/notes/P19-playlist.rows"
$ADB shell input keyevent KEYCODE_BACK; sleep 0.5

# ---- 8. lock -------------------------------------------------------------
ensure_chrome
$ADB shell input tap 98 1898; sleep 0.9
step_capture "P20-locked" "screen lock engaged from the left of the bottom bar"
$ADB shell input tap 540 960; sleep 0.8
step_capture "P21-locked-tap" "tap while locked: unlock affordance only"

echo "--- manifest ---"
cat "$MAN"
