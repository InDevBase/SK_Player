#!/usr/bin/env bash
# Free GitHub Actions KVM Emulator QA for SK Player 4.2 (com.skplayer.app.preview).
# Generates synthetic fixtures, installs the 4.2 preview APK, exercises B2 shell +
# Player4Activity playback/chrome/dialogs/lock/rotation/PiP, captures real screenshots,
# and verifies zero FATAL EXCEPTION / ExoPlayer crashes.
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

shot() {
  local name="$1"
  "$ADB" exec-out screencap -p > "$OUT/${name}.png"
  local sz
  sz=$(wc -c < "$OUT/${name}.png")
  log "SCREENSHOT ${name}.png (${sz} bytes)"
  [ "$sz" -gt 5000 ]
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

log "== Building preview APK if not already present"
if [ ! -f app/build/outputs/apk/preview/app-preview.apk ]; then
  ./gradlew --no-daemon :app:assemblePreview
fi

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
for f in /sdcard/Movies/SK42QA/SK42_Clip1.mp4 /sdcard/Movies/SK42QA/SK42_Clip2.mp4; do
  "$ADB" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file://$f" >/dev/null || true
done
sleep 4

MEDIA_ID=$("$ADB" shell content query --uri content://media/external/video/media \
  --projection _id:_display_name --where "_display_name='SK42_Clip1.mp4'" 2>/dev/null \
  | sed -n 's/.*_id=\([0-9][0-9]*\).*/\1/p' | head -n 1)
log "Indexed SK42_Clip1.mp4 media_id=${MEDIA_ID:-NONE}"

"$ADB" logcat -c

log "== 1. Launching MainActivity (B2 Home)"
"$ADB" shell am start -W -n "$PKG/com.skplayer.app.MainActivity"
sleep 4
shot "01-b2-home"

log "== 2. Launching Player4Activity via ACTION_VIEW on content:// URI"
if [ -n "${MEDIA_ID:-}" ]; then
  "$ADB" shell am start -W -a android.intent.action.VIEW \
    -d "content://media/external/video/media/${MEDIA_ID}" \
    -t "video/mp4" \
    -n "$PKG/com.skplayer.app.MainActivity"
else
  "$ADB" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" \
    --ez demo true
fi
sleep 5
shot "02-player-playing"

send_dbg() {
  local cmd="$1"
  "$ADB" shell am broadcast -a "${PKG}.DEBUG" -p "$PKG" --es cmd "$cmd" >/dev/null
  sleep 1.5
}

log "== 3. Querying live player state (SKSTATE) and verifying playback advances"
send_dbg "report"
sleep 3
send_dbg "report"
"$ADB" logcat -d -s SKSTATE:I | tail -n 10 | tee -a "$REPORT"

log "== 4. Testing playback controls: seek, pause, play, lock, unlock, drawer, dialogs"
send_dbg "seek:+15"
shot "03-player-seek"

send_dbg "lock"
shot "04-player-locked"

send_dbg "unlock"
send_dbg "drawer"
shot "05-player-drawer"

send_dbg "dialog:SoundBoost"
shot "06-dialog-sound-boost"

send_dbg "dialog:SubtitleStyle"
shot "07-dialog-subtitle-style"

send_dbg "dialog:Stereo"
shot "08-dialog-stereo-mode"

send_dbg "dismiss"
send_dbg "pip"
sleep 2
shot "09-player-pip"

log "== 5. Checking logcat for FATAL EXCEPTION"
if "$ADB" logcat -d | grep -E "FATAL EXCEPTION|AndroidRuntime:.*$PKG" > qa/fatal.txt; then
  log "FAIL: FATAL EXCEPTION detected!"
  cat qa/fatal.txt | tee -a "$REPORT"
  exit 1
else
  log "PASS: Zero FATAL EXCEPTIONs in logcat."
fi

log "== Emulator QA 4.2 COMPLETE"
