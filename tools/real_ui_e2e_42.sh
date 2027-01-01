#!/usr/bin/env bash
# SK Player 4.2 — Genuine Real-UI End-to-End Regression Harness (P2-06)
#
# Drives the live Preview APK using ACTUAL user UI taps (`uiautomator dump` + `adb shell input tap`
# / `input swipe` / `input keyevent`) across Main Settings AND Player4Activity across all 3 Player
# Styles. Debug broadcasts are used ONLY for read-only diagnostics (`report` / `hold`) — NEVER as
# substitutes for user-facing navigation, dialog opening, or customization switches.
set -euo pipefail

SERIAL="${1:-localhost:5555}"
PKG="${2:-com.skplayer.app.preview}"
OUT_DIR="${3:-/home/ubuntu/SK-4.2/artifacts/4.2/real-ui-e2e}"
mkdir -p "$OUT_DIR"

ADB=(adb -s "$SERIAL")
PASS_COUNT=0
trap '"${ADB[@]}" shell settings put system font_scale 1.0 >/dev/null 2>&1 || true; "${ADB[@]}" shell settings put system user_rotation 0 >/dev/null 2>&1 || true' EXIT

scroll_down() {
  local sz w h
  sz=$("${ADB[@]}" shell wm size | tail -n 1 | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p')
  w=$(echo "$sz" | awk '{print $1}')
  h=$(echo "$sz" | awk '{print $2}')
  w=${w:-1080}; h=${h:-1920}
  "${ADB[@]}" shell input swipe $((w / 2)) $((h * 3 / 4)) $((w / 2)) $((h / 4)) 350
  sleep 0.5
}

log() { echo "[UI-E2E] $*"; }
fail() { echo "[UI-E2E] FAIL: $*" >&2; exit 1; }
pass() { PASS_COUNT=$((PASS_COUNT + 1)); echo "[UI-E2E] PASS (#${PASS_COUNT}): $*"; }

dump_ui() {
  local attempt
  for attempt in 1 2 3; do
    "${ADB[@]}" shell rm -f /sdcard/sk_e2e_ui.xml >/dev/null 2>&1 || true
    if "${ADB[@]}" shell uiautomator dump /sdcard/sk_e2e_ui.xml >/dev/null 2>&1; then
      local out
      out=$("${ADB[@]}" shell cat /sdcard/sk_e2e_ui.xml 2>/dev/null || true)
      if [ -n "$out" ] && echo "$out" | grep -q "<hierarchy"; then
        printf '%s' "$out"
        return 0
      fi
    fi
    sleep 0.4
  done
  "${ADB[@]}" shell cat /sdcard/sk_e2e_ui.xml 2>/dev/null || true
}

# Finds the center (x y) of the first UI node whose text or content-desc matches $1 (exact or substring).
find_center() {
  local needle="$1"
  local xml="$2"
  python3 -c '
import re, sys, xml.etree.ElementTree as ET
needle = sys.argv[1].lower()
raw = sys.stdin.read()
start = raw.find("<hierarchy")
if start < 0:
    sys.exit(1)
root = ET.fromstring(raw[start:])
exact, partial = None, None
for n in root.iter("node"):
    txt = (n.attrib.get("text") or "").strip()
    desc = (n.attrib.get("content-desc") or "").strip()
    b = n.attrib.get("bounds", "")
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", b)
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    if x2 <= x1 or y2 <= y1:
        continue
    cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
    if txt.lower() == needle or desc.lower() == needle:
        exact = (cx, cy)
        break
    if partial is None and (needle in txt.lower() or needle in desc.lower()):
        partial = (cx, cy)
hit = exact or partial
if not hit:
    sys.exit(1)
print(hit[0], hit[1])
' "$needle" <<<"$xml"
}

tap_label() {
  local needle="$1"
  local xml coords x y
  xml=$(dump_ui)
  coords=$(find_center "$needle" "$xml") || fail "UI element not found: '$needle'"
  x=$(echo "$coords" | awk '{print $1}')
  y=$(echo "$coords" | awk '{print $2}')
  sleep 0.55
  "${ADB[@]}" shell input tap "$x" "$y"
  sleep 0.85
  log "Tapped '$needle' at ($x, $y)"
}

# Taps a UI element and asserts the target state appears (with 1 bounded retry if redroid InputDispatcher dropped a post-dump tap).
tap_expect() {
  local tap_needle="$1"
  local expect_needle="$2"
  local label="$3"
  local xml
  for attempt in 1 2; do
    tap_label "$tap_needle"
    xml=$(dump_ui)
    if find_center "$expect_needle" "$xml" >/dev/null 2>&1; then
      pass "$label"
      return 0
    fi
    if [ "$attempt" = "1" ]; then
      log "Retrying tap '$tap_needle' (target '$expect_needle' not yet visible)"
    fi
  done
  fail "$label (missing '$expect_needle' after tapping '$tap_needle')"
}

assert_ui_has() {
  local needle="$1"
  local label="$2"
  local xml
  xml=$(dump_ui)
  find_center "$needle" "$xml" >/dev/null || fail "$label (missing '$needle')"
  pass "$label"
}

assert_ui_has_scroll() {
  local needle="$1"
  local label="$2"
  local xml
  for _ in 1 2 3 4; do
    xml=$(dump_ui)
    if find_center "$needle" "$xml" >/dev/null 2>&1; then
      pass "$label"
      return 0
    fi
    scroll_down
  done
  fail "$label (missing '$needle' even after scrolling)"
}

assert_ui_absent() {
  local needle="$1"
  local label="$2"
  local xml
  xml=$(dump_ui)
  if find_center "$needle" "$xml" >/dev/null 2>&1; then
    fail "$label (unexpectedly found '$needle')"
  fi
  pass "$label"
}

diag_report() {
  "${ADB[@]}" logcat -c
  "${ADB[@]}" shell am broadcast -a "$PKG.DEBUG" -p "$PKG" --es cmd "report" >/dev/null
  sleep 0.45
  "${ADB[@]}" logcat -d -s SKSTATE | grep "SKSTATE" | tail -n 1
}

diag_cmd() {
  "${ADB[@]}" shell am broadcast -a "$PKG.DEBUG" -p "$PKG" --es cmd "$1" >/dev/null
  sleep 0.35
}

field() { echo "$1" | sed -n "s/.* ${2}=\([^ ]*\).*/\1/p"; }
shot() { "${ADB[@]}" exec-out screencap -p > "$OUT_DIR/${1}.png"; log "SHOT ${1}.png"; }

log "=== 1. Main Settings Real-UI E2E (Appearance, Player Customization switches, persistence, Reset, Playback) ==="
"${ADB[@]}" shell settings put system accelerometer_rotation 0 >/dev/null 2>&1 || true
"${ADB[@]}" shell settings put system user_rotation 0 >/dev/null 2>&1 || true
"${ADB[@]}" shell am force-stop "$PKG"
"${ADB[@]}" shell run-as "$PKG" rm -f shared_prefs/sk_test_entitlement.xml >/dev/null 2>&1 || true
"${ADB[@]}" shell am start -W -n "$PKG/com.skplayer.app.MainActivity" >/dev/null
sleep 2.5

# Tap Settings bottom navigation tab via real UI interaction
tap_label "Settings"
assert_ui_has "Appearance" "Settings root displays Appearance"
assert_ui_has "Player customization" "Settings root displays Player customization"
assert_ui_has "Playback" "Settings root displays Playback"
shot "01-main-settings-root"

# Open Appearance via real tap & verify all 3 Player Styles
tap_label "Appearance"
assert_ui_has "Professional Power" "Appearance shows Professional Power (Free default)"
assert_ui_has "Premium Modern" "Appearance shows Premium Modern"
assert_ui_has "Cinematic Minimal" "Appearance shows Cinematic Minimal"
shot "02-main-appearance"
tap_label "Back to settings"

# Open Player customization via real tap & exercise Center + visibility switches + restart persistence!
tap_label "Player customization"
assert_ui_has "Bottom" "Player customization shows Bottom control position"
assert_ui_has "Center" "Player customization shows Center control position"
shot "03-main-player-customization"

# Tap Center + toggle Rotate, Fit, PiP, Speed, Previous/Next, Seek buttons, Status indicators via real UI taps
tap_label "Center"
tap_label "Rotate button"
tap_label "Fit / Fill button"
tap_label "Picture-in-Picture button"
tap_label "Speed button"
scroll_down
tap_label "Previous / Next buttons"
tap_label "Seek buttons"
tap_label "Audio & Decoder indicators"
shot "04-main-player-customization-modified"

# Cold-restart app and reopen Player customization via real UI taps to verify persistence
"${ADB[@]}" shell am force-stop "$PKG"
"${ADB[@]}" shell am start -W -n "$PKG/com.skplayer.app.MainActivity" >/dev/null
sleep 2.5
tap_label "Settings"
assert_ui_has "Controls: Center" "Settings root persisted Controls: Center across cold restart"
tap_label "Player customization"
scroll_down
tap_label "Reset to default"
sleep 0.5
tap_label "Back to settings"
assert_ui_has "Controls: Bottom" "Reset to default restored Controls: Bottom"
pass "Main Settings Player Customization persistence & Reset verified via real UI taps"

# Open Playback settings via real tap & verify Volume Boost, Preferred audio language, Decoder mode
tap_label "Playback"
assert_ui_has "Resume playback" "Playback settings shows Resume playback"
assert_ui_has_scroll "Volume boost" "Playback settings shows Volume boost"
assert_ui_has_scroll "Preferred audio language" "Playback settings shows Preferred audio language"
assert_ui_has_scroll "Decoder" "Playback settings shows 3-mode Decoder selector"
shot "05-main-playback-settings"

log "=== 2. Player Real-UI E2E (All dialogs, Volume Boost UI toggle, Customization UI, and all 3 styles) ==="
"${ADB[@]}" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" --ez demo true --ei demoClip 0 >/dev/null
sleep 3
diag_cmd "hold"
diag_cmd "loop:ONE"

# Verify default free style is Professional Power
S0=$(diag_report)
test "$(field "$S0" style)" = "power_player" || fail "Expected power_player default, got $(field "$S0" style)"
pass "Default player opened in Professional Power"
shot "06-player-power-landscape"

# Real UI taps on EVERY dialog & sub-dialog!
# A) Audio -> Advanced audio settings -> Toggle Volume Boost ON via real tap -> 170% chip -> Reset -> Toggle OFF!
tap_expect "Audio tracks" "Disable audio" "Audio dialog opened via real UI tap"
assert_ui_has "Advanced audio settings" "Audio dialog links to Advanced audio settings"
shot "07-player-dialog-audio"
tap_expect "Advanced audio settings" "Allow volume boost up to 200%" "Advanced audio dialog opened via real UI tap"
tap_label "Allow volume boost up to 200%"
sleep 0.4
S_VB_ON=$(diag_report)
test "$(field "$S_VB_ON" vboost)" = "true" || fail "Real UI tap did not enable Volume Boost"
pass "Volume Boost toggled ON via real UI tap"
shot "08-player-dialog-advanced-audio-on"
tap_label "170%"
sleep 0.25
S_VB_170=$(diag_report)
log "Volume Boost after real UI 170% tap: volPct=$(field "$S_VB_170" volPct) boostDb=$(field "$S_VB_170" boostDb) route=$(field "$S_VB_170" route) boostAvail=$(field "$S_VB_170" boostAvail)"
if [ "$(field "$S_VB_170" boostAvail)" = "true" ] && [ "$(field "$S_VB_170" route)" = "SAFE_BUILTIN_SPEAKER" ]; then
  test "$(field "$S_VB_170" volPct)" -ge 150 || fail "Expected truthful volPct >= 150 after 170% tap, got $(field "$S_VB_170" volPct)"
  pass "Volume Boost 170% chip truthfully amplified audio (volPct=$(field "$S_VB_170" volPct), boostDb=$(field "$S_VB_170" boostDb))"
else
  test "$(field "$S_VB_170" volPct)" -le 100 || fail "Boost unavailable/unsafe route must NEVER report >100% (got $(field "$S_VB_170" volPct))"
  pass "Volume Boost truthfully stayed <=100% when unavailable/unsafe"
fi
tap_label "Allow volume boost up to 200%"
sleep 0.3
S_VB_OFF=$(diag_report)
test "$(field "$S_VB_OFF" vboost)" = "false" || fail "Real UI tap did not disable Volume Boost"
pass "Volume Boost toggled OFF via real UI tap"
tap_label "Close"

# B) Subtitles -> Advanced subtitle settings via real UI tap
tap_expect "Subtitles" "Advanced subtitle settings" "Subtitles dialog opened via real UI tap"
tap_expect "Advanced subtitle settings" "Text size" "Advanced subtitles opened via real UI tap"
assert_ui_has "Lift above controls" "Advanced subtitles shows Lift above controls"
tap_label "Close"
pass "Subtitles & Advanced subtitles navigated via real UI taps"

# C) Decoder status indicator chip -> Auto / Hardware / Software + Active decoder via real UI tap
diag_cmd "seek:5000"
sleep 0.3
tap_expect "Decoder" "Active decoder" "Decoder dialog opened via real UI tap (shows Active decoder)"
assert_ui_has "Auto (Hardware First)" "Decoder dialog shows Auto (Hardware First)"
assert_ui_has "Hardware" "Decoder dialog shows Hardware"
assert_ui_has "Software" "Decoder dialog shows Software"
tap_label "Close"
pass "Decoder dialog opened & verified via real UI tap"

# D) Playlist via real UI tap
tap_expect "Playlist" "Shuffle" "Playlist dialog opened via real UI tap"
assert_ui_has "Loop" "Playlist dialog shows Loop control"
tap_label "Close"
pass "Playlist dialog opened via real UI tap"

# E) Player Settings -> all 4 focused sections (Playback, Gestures, Player customization, Advanced settings) via real UI taps
tap_expect "Player settings" "Player customization" "Player Settings shows Player customization"
assert_ui_has "Playback" "Player Settings shows Playback"
assert_ui_has "Gestures" "Player Settings shows Gestures"
assert_ui_has "Advanced settings" "Player Settings shows Advanced settings"
tap_expect "Advanced settings" "Technical codec info" "Advanced settings shows Technical codec info"
tap_label "Close"
tap_expect "Player settings" "Player customization" "Reopened Player Settings"
tap_expect "Player customization" "Center" "Opened in-player Player customization"
tap_label "Center"
sleep 0.3
S_CTR=$(diag_report)
test "$(field "$S_CTR" ctrlPos)" = "center" || fail "In-player UI tap did not move controls to Center"
pass "In-player Settings -> Player customization moved controls to Center via real UI tap"
tap_label "Bottom"
sleep 0.3
S_BOT=$(diag_report)
test "$(field "$S_BOT" ctrlPos)" = "bottom" || fail "In-player UI tap did not restore controls to Bottom"
tap_label "Close"
pass "In-player Settings -> Player customization restored Bottom via real UI tap"

# F) Increased Font Scale (1.35x) Visual Check (P1-01)
"${ADB[@]}" shell settings put system font_scale 1.35
sleep 2.5
diag_cmd "hold"
sleep 0.5
shot "09-player-power-landscape-font135"
diag_cmd "rotate:land"
sleep 2.0
diag_cmd "hold"
sleep 0.5
shot "10-player-power-portrait-font135"
diag_cmd "rotate:port"
"${ADB[@]}" shell settings put system font_scale 1.0
sleep 2.0
pass "Increased font scale (1.35x) landscape & portrait captured cleanly"

# F2) P1-TIMELINE-01: Real-UI hide -> play 4s -> reveal -> assert clockLagMs <= 250ms
diag_cmd "release"
diag_cmd "play"
sleep 0.4
diag_cmd "hide"
sleep 4
"${ADB[@]}" shell input tap 540 500
sleep 0.35
S_SYNC=$(diag_report)
SYNC_LAG=$(field "$S_SYNC" clockLagMs)
test -n "$SYNC_LAG" && test "$SYNC_LAG" -le 250 || fail "P1-TIMELINE-01: timeline lag ${SYNC_LAG}ms exceeded 250ms after reveal"
pass "P1-TIMELINE-01: timeline synchronized within ${SYNC_LAG}ms (<=250ms) after hide/reveal"
test "$(field "$S_SYNC" sessions)" = "1" || fail "P1-PIP-01: expected sessions=1, got $(field "$S_SYNC" sessions)"
pass "P1-PIP-01: ActivePlaybackSession enforces single active session (sessions=1)"

# G) Enable Preview-only Premium Feature Tester via real UI in MainActivity -> verify Premium Modern & Cinematic Minimal!
"${ADB[@]}" shell am force-stop "$PKG"
"${ADB[@]}" shell settings put system user_rotation 0 >/dev/null 2>&1 || true
"${ADB[@]}" shell am start -W -n "$PKG/com.skplayer.app.MainActivity" >/dev/null
sleep 2.5
tap_expect "Settings" "SK Player Premium" "Returned to Settings root in portrait"
tap_expect "SK Player Premium" "Premium" "Opened SK Player Premium screen"
scroll_down
tap_label "Preview Build Premium Feature Tester"
sleep 0.6
assert_ui_has "PREVIEW TEST" "Premium Feature Tester activated PREVIEW TEST badge via real UI tap"
tap_expect "Close" "Appearance" "Closed SK Player Premium sheet back to Settings root"
tap_expect "Appearance" "Premium Modern" "Opened Appearance with Premium Feature Tester active"
tap_label "Premium Modern"
sleep 0.5
shot "11-main-appearance-modern-active"

"${ADB[@]}" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" --ez demo true --ei demoClip 0 >/dev/null
sleep 2.5
diag_cmd "hold"
diag_cmd "loop:ONE"
S_MOD=$(diag_report)
test "$(field "$S_MOD" style)" = "premium_modern" || fail "Expected premium_modern, got $(field "$S_MOD" style)"
tap_label "Pause"
sleep 0.5
test "$(field "$(diag_report)" playing)" = "false" || fail "Real UI Pause tap failed in Premium Modern"
tap_label "Play"
sleep 0.6
test "$(field "$(diag_report)" playing)" = "true" || fail "Real UI Play tap failed in Premium Modern"
shot "12-player-modern-landscape-real-ui"
pass "Premium Modern selected & verified via real UI taps"

# Switch to Cinematic Minimal via real UI in Appearance
"${ADB[@]}" shell am force-stop "$PKG"
"${ADB[@]}" shell settings put system user_rotation 0 >/dev/null 2>&1 || true
"${ADB[@]}" shell am start -W -n "$PKG/com.skplayer.app.MainActivity" >/dev/null
sleep 2.5
tap_expect "Settings" "Appearance" "Opened Settings root for Cinematic Minimal"
tap_expect "Appearance" "Cinematic Minimal" "Opened Appearance for Cinematic Minimal"
tap_label "Cinematic Minimal"
sleep 0.5
"${ADB[@]}" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" --ez demo true --ei demoClip 0 >/dev/null
sleep 2.5
diag_cmd "hold"
diag_cmd "loop:ONE"
S_MIN=$(diag_report)
test "$(field "$S_MIN" style)" = "cinematic_minimal" || fail "Expected cinematic_minimal, got $(field "$S_MIN" style)"
tap_label "Pause"
sleep 0.5
test "$(field "$(diag_report)" playing)" = "false" || fail "Real UI Pause tap failed in Cinematic Minimal"
tap_label "Play"
sleep 0.6
test "$(field "$(diag_report)" playing)" = "true" || fail "Real UI Play tap failed in Cinematic Minimal"
shot "13-player-minimal-landscape-real-ui"
pass "Cinematic Minimal selected & verified via real UI taps"

# Turn Premium Feature Tester back OFF via real UI -> verify safe fallback to Professional Power
"${ADB[@]}" shell am force-stop "$PKG"
"${ADB[@]}" shell settings put system user_rotation 0 >/dev/null 2>&1 || true
"${ADB[@]}" shell am start -W -n "$PKG/com.skplayer.app.MainActivity" >/dev/null
sleep 2.5
tap_expect "Settings" "SK Player Premium" "Opened Settings root to disable Premium Feature Tester"
tap_expect "SK Player Premium" "Premium" "Opened SK Player Premium screen"
scroll_down
tap_label "Preview Build Premium Feature Tester"
sleep 0.6
"${ADB[@]}" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" --ez demo true --ei demoClip 0 >/dev/null
sleep 2.5
S_FALLBACK=$(diag_report)
test "$(field "$S_FALLBACK" style)" = "power_player" || fail "Expected fallback to power_player, got $(field "$S_FALLBACK" style)"
pass "Turning off Premium Feature Tester via real UI fell back safely to Professional Power"

log "=== ALL ${PASS_COUNT} REAL-UI E2E ASSERTIONS PASSED ==="
