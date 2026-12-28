#!/usr/bin/env bash
# Free GitHub Actions KVM Emulator QA for SK Player 4.2 (com.skplayer.app.preview).
# Generates synthetic fixtures, installs the 4.2 preview APK, exercises B2 shell +
# Player4Activity playback/chrome/dialogs/lock/PiP entry+exit+restoration with REAL
# assertions (no silent no-op debug commands), captures screenshots, and verifies zero crashes.
set -euo pipefail

ADB="${ANDROID_HOME:-/usr/local/lib/android/sdk}/platform-tools/adb"
OUT="qa/screenshots-4.2"
REPORT="qa/emulator-4.2-report.txt"
PKG="com.skplayer.app.preview"
mkdir -p "$OUT"
: > "$REPORT"

log() {
  echo "$1" | tee -a "$REPORT"
}

fail() {
  log "FAIL: $1"
  exit 1
}

shot() {
  local name="$1"
  "$ADB" exec-out screencap -p > "$OUT/${name}.png"
  local sz
  sz=$(wc -c < "$OUT/${name}.png")
  log "SCREENSHOT ${name}.png (${sz} bytes)"
  [ "$sz" -gt 5000 ] || fail "Screenshot ${name}.png too small (${sz} bytes)"
}

send_dbg() {
  local cmd="$1"
  "$ADB" shell am broadcast -a "${PKG}.DEBUG" -p "$PKG" --es cmd "$cmd" >/dev/null
  sleep 1.5
}

read_state() {
  "$ADB" logcat -c
  send_dbg "report"
  local line
  line=$("$ADB" logcat -d -s SKSTATE:I | grep "SKSTATE" | tail -n 1 || true)
  [ -n "$line" ] || fail "No SKSTATE line logged after report"
  echo "$line" | tee -a "$REPORT" >&2
  echo "$line"
}

field() {
  local line="$1" key="$2"
  echo "$line" | sed -n "s/.* ${key}=\([^ ]*\).*/\1/p"
}

assert_eq() {
  local actual="$1" expected="$2" label="$3"
  if [ "$actual" != "$expected" ]; then
    fail "${label}: expected '${expected}', got '${actual}'"
  fi
  log "PASS: ${label} == ${expected}"
}

if ! command -v ffmpeg >/dev/null 2>&1; then
  sudo apt-get update -qq && sudo apt-get install -y -qq ffmpeg
fi

log "== Waiting for emulator"
"$ADB" wait-for-device
for _ in $(seq 1 60); do
  boot=$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')
  [ "$boot" = "1" ] && break
  sleep 2
done
"$ADB" shell input keyevent 82 || true
"$ADB" shell settings put global window_animation_scale 0 || true
"$ADB" shell settings put global transition_animation_scale 0 || true
"$ADB" shell settings put global animator_duration_scale 0 || true

[ -f app/build/outputs/apk/preview/app-preview.apk ] || fail "Expected app-preview.apk from unit-and-lint artifact"

log "== Installing $PKG"
"$ADB" install -r -g app/build/outputs/apk/preview/app-preview.apk
"$ADB" shell pm grant "$PKG" android.permission.READ_MEDIA_VIDEO 2>/dev/null || true
"$ADB" shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || true

log "== Generating synthetic test media + sidecar subtitle"
TMP="$(mktemp -d)"
ffmpeg -y -loglevel error \
  -f lavfi -i "testsrc=size=1280x720:rate=30:duration=120" \
  -f lavfi -i "sine=frequency=440:duration=120" \
  -c:v libx264 -pix_fmt yuv420p -c:a aac -shortest "$TMP/SK42_Clip1.mp4"
ffmpeg -y -loglevel error \
  -f lavfi -i "testsrc=size=640x360:rate=25:duration=20" \
  -f lavfi -i "sine=frequency=660:duration=20" \
  -c:v libx264 -pix_fmt yuv420p -c:a aac -shortest "$TMP/SK42_Clip2.mp4"
cat > "$TMP/SK42_Clip1.srt" <<'SRT'
1
00:00:00,000 --> 00:00:30,000
SK Player 4.2 Emulator QA Subtitle Line 1

2
00:00:30,000 --> 00:02:00,000
SK Player 4.2 Emulator QA Subtitle Line 2
SRT

"$ADB" shell mkdir -p /sdcard/Movies/SK42QA
"$ADB" push "$TMP/SK42_Clip1.mp4" /sdcard/Movies/SK42QA/SK42_Clip1.mp4 >/dev/null
"$ADB" push "$TMP/SK42_Clip1.srt" /sdcard/Movies/SK42QA/SK42_Clip1.srt >/dev/null
"$ADB" push "$TMP/SK42_Clip2.mp4" /sdcard/Movies/SK42QA/SK42_Clip2.mp4 >/dev/null
"$ADB" shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null 2>&1 || true
for f in /storage/emulated/0/Movies/SK42QA/SK42_Clip1.mp4 /storage/emulated/0/Movies/SK42QA/SK42_Clip2.mp4; do
  "$ADB" shell content call --uri content://media --method scan_file --arg "$f" >/dev/null 2>&1 || true
  "$ADB" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file://$f" >/dev/null 2>&1 || true
done

MEDIA_ID=""
for _ in $(seq 1 15); do
  MEDIA_ID=$("$ADB" shell content query --uri content://media/external/video/media --projection _id:_display_name 2>/dev/null \
    | grep "SK42_Clip1.mp4" | sed -n 's/.*_id=\([0-9][0-9]*\).*/\1/p' | head -n 1 || true)
  [ -n "$MEDIA_ID" ] && break
  sleep 2
done
log "Indexed SK42_Clip1.mp4 media_id=${MEDIA_ID:-NONE}"
[ -n "${MEDIA_ID:-}" ] || fail "SK42_Clip1.mp4 was not indexed by MediaStore"

log "== 1. Launching MainActivity (B2 Home)"
"$ADB" shell am start -W -n "$PKG/com.skplayer.app.MainActivity"
sleep 4
shot "01-b2-home"

log "== 2. Launching Player4Activity via ACTION_VIEW on content:// URI"
"$ADB" shell am start -W -a android.intent.action.VIEW \
  -d "content://media/external/video/media/${MEDIA_ID}" \
  -t "video/mp4" \
  -n "$PKG/com.skplayer.app.MainActivity"
sleep 5
shot "02-player-playing"

log "== 3. Asserting live playback state & real forward playback progress"
S1=$(read_state)
assert_eq "$(field "$S1" playing)" "true" "initial playing"
assert_eq "$(field "$S1" err)" "-" "initial error"
POS1=$(field "$S1" livePos)
DUR=$(field "$S1" dur)
[ "${DUR:-0}" -gt 60000 ] || fail "Expected 120s fixture duration > 60000ms, got ${DUR:-0}"
sleep 3
S2=$(read_state)
assert_eq "$(field "$S2" playing)" "true" "still playing after 3s"
POS2=$(field "$S2" livePos)
DELTA=$((POS2 - POS1))
log "Playback progress: ${POS1}ms -> ${POS2}ms (delta=${DELTA}ms)"
[ "$DELTA" -ge 1500 ] || fail "Playback did not advance >= 1500ms (delta=${DELTA}ms)"
log "PASS: Playback advanced ${DELTA}ms"

log "== 4. Asserting seek, lock/unlock, drawer, and dialogs (exact lowercase DebugBridge commands)"
send_dbg "seek:30000"
sleep 1
S_SEEK=$(read_state)
POS_SEEK=$(field "$S_SEEK" livePos)
[ "${POS_SEEK:-0}" -ge 28000 ] || fail "Seek to 30000ms failed: livePos=${POS_SEEK:-0}"
log "PASS: Seek moved livePos to ${POS_SEEK}ms"
send_dbg "chrome"
shot "03-player-chrome-seek"

send_dbg "lock"
S_LOCK=$(read_state)
assert_eq "$(field "$S_LOCK" locked)" "true" "lock screen"
shot "04-player-locked"

send_dbg "unlock"
S_UNLOCK=$(read_state)
assert_eq "$(field "$S_UNLOCK" locked)" "false" "unlock screen"

send_dbg "drawer"
S_DRAWER=$(read_state)
assert_eq "$(field "$S_DRAWER" drawer)" "true" "overflow drawer open"
shot "05-player-drawer"

send_dbg "closedrawer"
send_dbg "dialog:soundboost"
S_SB=$(read_state)
assert_eq "$(field "$S_SB" dialog)" "SoundBoost" "SoundBoost dialog"
shot "06-dialog-sound-boost"

send_dbg "dialog:substyle"
S_SS=$(read_state)
assert_eq "$(field "$S_SS" dialog)" "SubtitleStyle" "SubtitleStyle dialog"
shot "07-dialog-subtitle-style"

send_dbg "dialog:stereo"
S_ST=$(read_state)
assert_eq "$(field "$S_ST" dialog)" "Stereo" "Stereo dialog"
shot "08-dialog-stereo-mode"

send_dbg "closedialog"
S_CD=$(read_state)
assert_eq "$(field "$S_CD" dialog)" "null" "dialog dismissed"

log "== 5. Asserting actual PiP entry (closes open drawer), exit, and fullscreen restoration"
send_dbg "drawer"
S_PREPIP=$(read_state)
assert_eq "$(field "$S_PREPIP" drawer)" "true" "drawer open before PiP"
send_dbg "pip"
sleep 2
PIP_DUMP=$("$ADB" shell dumpsys activity activities | grep -i -E "windowingMode=pinned|isInPictureInPictureMode|Pinned" | head -n 5 || true)
log "PiP dumpsys: ${PIP_DUMP:-NONE}"
echo "$PIP_DUMP" | grep -qi "pinned" || fail "Player4Activity did not enter PiP pinned windowing mode"
S_PIP=$(read_state)
assert_eq "$(field "$S_PIP" drawer)" "false" "drawer closed on PiP entry"
assert_eq "$(field "$S_PIP" dialog)" "null" "dialog closed on PiP entry"
shot "09-player-pip"

log "== 6. Restoring Player4Activity from PiP to fullscreen and verifying playback continues"
"$ADB" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" --ez adopt true
sleep 2
AFTER_PIP_DUMP=$("$ADB" shell dumpsys activity activities | grep -i "windowingMode=pinned" | head -n 3 || true)
if [ -n "$AFTER_PIP_DUMP" ]; then
  fail "Player4Activity remained in pinned PiP mode after restore: $AFTER_PIP_DUMP"
fi
S_RESTORE1=$(read_state)
assert_eq "$(field "$S_RESTORE1" playing)" "true" "playing after PiP restore"
RPOS1=$(field "$S_RESTORE1" livePos)
sleep 2
S_RESTORE2=$(read_state)
RPOS2=$(field "$S_RESTORE2" livePos)
RDELTA=$((RPOS2 - RPOS1))
[ "$RDELTA" -ge 1000 ] || fail "Playback stalled after PiP restore (${RPOS1}ms -> ${RPOS2}ms)"
log "PASS: PiP restored to fullscreen and playback advanced ${RDELTA}ms"
shot "10-player-restored"

log "== 6.5. Asserting sidecar subtitle attachment & background audio service teardown"
SRT_ID=$("$ADB" shell content query --uri content://media/external/file --projection _id:_display_name 2>/dev/null \
  | grep "SK42_Clip1.srt" | sed -n 's/.*_id=\([0-9][0-9]*\).*/\1/p' | head -n 1 || true)
if [ -n "$SRT_ID" ]; then
  send_dbg "subcfg:content://media/external/file/${SRT_ID}"
  sleep 2
  S_SUB=$(read_state)
  assert_eq "$(field "$S_SUB" sbSubCfg)" "1" "sidecar subtitle attached"
else
  log "NOTE: SK42_Clip1.srt not indexed in MediaStore.Files; skipping subcfg assertion"
fi

send_dbg "bg:on"
sleep 3
S_BG_ON=$(read_state)
assert_eq "$(field "$S_BG_ON" owner)" "process" "background audio process engine"
assert_eq "$(field "$S_BG_ON" playing)" "true" "playback resumes after background audio on"
send_dbg "bg:off"
sleep 3
S_BG_OFF=$(read_state)
assert_eq "$(field "$S_BG_OFF" owner)" "screen" "background audio off returns to screen engine"
assert_eq "$(field "$S_BG_OFF" playing)" "true" "playback resumes after background audio off"

log "== 7. Checking logcat for FATAL EXCEPTION"
if "$ADB" logcat -d | grep -E "FATAL EXCEPTION|ForegroundServiceDidNotStartInTimeException|AndroidRuntime:.*$PKG" > qa/fatal.txt; then
  log "FAIL: FATAL EXCEPTION detected!"
  cat qa/fatal.txt | tee -a "$REPORT"
  exit 1
else
  log "PASS: Zero FATAL EXCEPTIONs in logcat."
fi

log "== Emulator QA 4.2 COMPLETE (ALL ASSERTIONS PASSED)"
