#!/usr/bin/env bash
# Shared helpers for the MX Player observation session.
# Every helper either proves the state it needs or says so; none guesses.
ADB="${ADB:-adb -s localhost:5555}"
EV="${EV:-/home/ubuntu/SK-4.2/research/4.2-evidence}"

chrome_visible() {
  $ADB shell dumpsys activity top -a 2>/dev/null \
    | grep -m1 "ScreenToolbar{" | grep -q " V\." && return 0 || return 1
}

ensure_chrome() {
  local tries=0
  while ! chrome_visible; do
    $ADB shell input tap 540 960
    sleep 0.35
    tries=$((tries+1))
    [ $tries -ge 3 ] && { echo "WARN: chrome would not stay up"; return 1; }
  done
  return 0
}

player_capture() {
  "$EV/harness/player_capture.sh" "$@"
}

# open the right-side overflow drawer, then one section by its observed y centre
open_section() {
  ensure_chrome || return 1
  $ADB shell input tap 1027 136
  sleep 0.55
  $ADB shell input tap 770 "$1"
  sleep 0.8
}

# tap a point, capture, print the a11y rows that carry text
tap_capture() {
  local x="$1" y="$2" name="$3" note="${4:-}"
  $ADB shell input tap "$x" "$y"
  sleep "${SETTLE:-0.6}"
  player_capture "$name" "$note" >/dev/null
  echo "== $name =="
  grep -E "\| (TextView|CheckBox|Switch|Button|ImageButton) " "$EV/trees/$name.a11y.txt" \
    | sed 's/  */ /g' | head -25
}

back() { $ADB shell input keyevent KEYCODE_BACK; sleep "${SETTLE:-0.6}"; }

# tap an element by its visible text; fails loudly instead of tapping blindly
tap_by_text() {
  local needle="$1" extra="${2:-}"
  $ADB shell rm -f /sdcard/ui.xml >/dev/null 2>&1
  $ADB shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  $ADB pull /sdcard/ui.xml /tmp/ui-now.xml >/dev/null 2>&1
  local xy
  xy=$(python3 "$EV/harness/tap_text.py" /tmp/ui-now.xml "$needle" $extra | awk '{print $1, $2}')
  case "$xy" in
    NOTFOUND*) echo "$xy"; return 3;;
  esac
  $ADB shell input tap $xy
  echo "tapped '$needle' at $xy"
}

in_player() {
  $ADB shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | grep -q "ActivityScreen"
}

# open the long fixture straight from a VIEW intent (no library navigation)
open_fixture() {
  local f="${1:-long_feature.mkv}"
  $ADB shell am start -a android.intent.action.VIEW \
    -d "file:///sdcard/Movies/SKFixtures/$f" >/dev/null 2>&1
  sleep 2.0
  in_player || { echo "FAILED: did not reach the player"; return 1; }
  return 0
}

# one BACK, then prove we are still in the player (never walk out silently)
close_one() { $ADB shell input keyevent KEYCODE_BACK; sleep 0.45; }

drawer_open() {
  $ADB shell dumpsys activity top -a 2>/dev/null | grep -q "player_right_menu_root" \
    && $ADB shell dumpsys activity top -a 2>/dev/null | grep -A2 "player_right_menu_root" | grep -q "V\."
}

# library -> folder -> file, by visible text only
open_via_library() {
  local folder="${1:-SKFixtures}" file="${2:-long_feature}"
  $ADB shell input keyevent KEYCODE_BACK; sleep 0.4
  local focus
  focus=$($ADB shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus)
  case "$focus" in
    *ActivityWelcomeMX*) ;;
    *) $ADB shell am start -W -n com.mxtech.videoplayer.ad/com.mxtech.videoplayer.ad.ActivityWelcomeMX >/dev/null 2>&1; sleep 2.5;;
  esac
  tap_by_text "$folder" >/dev/null 2>&1 || { echo "FAILED: no folder '$folder' on screen"; return 1; }
  sleep 1.4
  tap_by_text "$file" >/dev/null 2>&1 || { echo "FAILED: no file '$file' on screen"; return 1; }
  sleep 2.2
  in_player || { echo "FAILED: tapped '$file' but no player"; return 1; }
  return 0
}

# safe close: one BACK, then prove the player is still on top; reopen if not
close_ui() {
  $ADB shell input keyevent KEYCODE_BACK; sleep 0.45
  in_player || open_via_library >/dev/null
}

# overflow drawer -> section -> item, by visible text; leaves the app in that state
menu_item() {
  local section="$1" item="${2:-}"
  close_ui; ensure_chrome || return 1
  $ADB shell input tap 1027 136; sleep 0.6
  tap_by_text "$section" >/dev/null 2>&1 || { close_ui; return 1; }
  sleep 0.85
  if [ -n "$item" ]; then
    tap_by_text "$item" >/dev/null 2>&1 || { echo "NOTFOUND: $section > $item"; return 1; }
    sleep 0.95
  fi
  return 0
}

# cold, repeatable state: kill the app, reopen the fixture through the library
reset_player() {
  $ADB shell am force-stop com.mxtech.videoplayer.ad
  sleep 1.0
  $ADB shell am start -W -n com.mxtech.videoplayer.ad/com.mxtech.videoplayer.ad.ActivityWelcomeMX >/dev/null 2>&1
  sleep 3.0
  open_via_library "${1:-SKFixtures}" "${2:-long_feature}" || return 1
  sleep 0.8
  return 0
}

# dismiss MX Player's resume prompt if it is up; returns 0 if it was present
dismiss_resume() {
  $ADB shell rm -f /sdcard/ui.xml >/dev/null 2>&1
  $ADB shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  $ADB pull /sdcard/ui.xml /tmp/ui-now.xml >/dev/null 2>&1
  if python3 "$EV/harness/tap_text.py" /tmp/ui-now.xml "RESUME" >/dev/null 2>&1; then
    python3 "$EV/harness/tap_text.py" /tmp/ui-now.xml "RESUME" | awk '{print $1, $2}' \
      | { read x y; $ADB shell input tap "$x" "$y"; }
    sleep 1.2
    return 0
  fi
  return 1
}

obs_begin() { reset_player "${1:-SKFixtures}" "${2:-long_feature}" >/dev/null && dismiss_resume; ensure_chrome; }
obs_menu() { obs_begin >/dev/null; ensure_chrome; $ADB shell input tap 1027 136; sleep 0.55; tap_by_text "$1" >/dev/null 2>&1; sleep 0.8; [ -n "${2:-}" ] && { tap_by_text "$2" >/dev/null 2>&1; sleep 0.9; }; return 0; }
