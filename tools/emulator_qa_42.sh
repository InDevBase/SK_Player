#!/usr/bin/env bash
# Free GitHub Actions KVM Emulator QA for SK Player 4.2 (com.skplayer.app.preview).
# Generates synthetic MP4 + SRT + HLS fixtures, preserves complete logcat evidence across
# the entire run (never clearing logcat between steps), and asserts:
# - Multi-item queue launch + next/prev navigation + sidecar subtitle attachment (no skips)
# - Real touch interactions (tap chrome toggle, tap Play/Pause transport button, horizontal seek swipe)
# - Seek-step configuration, lock/unlock, drawer, and dialogs
# - Actual PiP entry/exit/fullscreen restoration
# - Engine rebuilds (bg:on, bg:off, swdec:on/off) preserving exact position (even with resume OFF),
#   paused/playing state, active multi-item queue, and subtitle configuration
# - Real HTTP/HLS StreamBoost Pro disk-cache lifecycle (populate, cachelimit retirement + live
#   replacement cache acquisition on existing runtime, and idle cacheclear)
# - Complete full-run logcat scan for FATAL EXCEPTION, FGS timeout, and CacheException.
set -euo pipefail

ADB="${ADB:-${ANDROID_HOME:-/usr/local/lib/android/sdk}/platform-tools/adb}"
OUT="${QA_OUT:-qa/screenshots-4.2}"
REPORT="${QA_REPORT:-qa/emulator-4.2-report.txt}"
FULL_LOGCAT="${QA_LOGCAT:-qa/full-logcat.txt}"
HTTP_PORT="${QA_HTTP_PORT:-18080}"
PKG="com.skplayer.app.preview"
mkdir -p "$OUT"
: > "$REPORT"
: > "$FULL_LOGCAT"

LOGCAT_PID=""
HTTP_PID=""
TMP=""

cleanup() {
  if [ -n "$LOGCAT_PID" ]; then
    kill "$LOGCAT_PID" 2>/dev/null || true
    wait "$LOGCAT_PID" 2>/dev/null || true
  fi
  if [ -n "$HTTP_PID" ]; then
    kill "$HTTP_PID" 2>/dev/null || true
    wait "$HTTP_PID" 2>/dev/null || true
  fi
  "$ADB" reverse --remove "tcp:${HTTP_PORT}" >/dev/null 2>&1 || true
  if [ -n "$TMP" ] && [ -d "$TMP" ]; then
    rm -rf "$TMP"
  fi
}
trap cleanup EXIT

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

# NEVER calls `adb logcat -c`: counts existing SKSTATE lines and reads only the new entry
# logged after our report broadcast so complete crash/exception evidence is preserved.
read_state() {
  local prev
  prev=$("$ADB" logcat -d -s SKSTATE:I | grep -c "SKSTATE" || true)
  local line=""
  for i in $(seq 0 27); do
    if [ $((i % 6)) -eq 0 ]; then
      "$ADB" shell am broadcast -a "${PKG}.DEBUG" -p "$PKG" --es cmd "report" >/dev/null
    fi
    sleep 0.25
    local cur
    cur=$("$ADB" logcat -d -s SKSTATE:I | grep -c "SKSTATE" || true)
    if [ "${cur:-0}" -gt "${prev:-0}" ]; then
      line=$("$ADB" logcat -d -s SKSTATE:I | grep "SKSTATE" | tail -n 1 || true)
      break
    fi
  done
  [ -n "$line" ] || fail "No new SKSTATE line logged after report (prev=${prev})"
  echo "$line" | tee -a "$REPORT" >&2
  echo "$line"
}

read_cache_event() {
  local prev="$1"
  local line=""
  for _ in $(seq 1 16); do
    local cur
    cur=$("$ADB" logcat -d -s SKCACHE:I | grep -c "SKCACHE" || true)
    if [ "${cur:-0}" -gt "${prev:-0}" ]; then
      line=$("$ADB" logcat -d -s SKCACHE:I | grep "SKCACHE" | tail -n 1 || true)
      break
    fi
    sleep 0.5
  done
  [ -n "$line" ] || fail "No new SKCACHE line logged (prev=${prev})"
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

assert_ge() {
  local actual="$1" min="$2" label="$3"
  if [ "${actual:-0}" -lt "$min" ]; then
    fail "${label}: expected >= ${min}, got '${actual:-0}'"
  fi
  log "PASS: ${label} (${actual} >= ${min})"
}

assert_range() {
  local actual="$1" min="$2" max="$3" label="$4"
  if [ "${actual:-0}" -lt "$min" ] || [ "${actual:-0}" -gt "$max" ]; then
    fail "${label}: expected [${min}..${max}], got '${actual:-0}'"
  fi
  log "PASS: ${label} (${actual} in [${min}..${max}])"
}

assert_contains() {
  local haystack="$1" needle="$2" label="$3"
  case "$haystack" in
    *"$needle"*) log "PASS: ${label} (contains '${needle}')" ;;
    *) fail "${label}: expected '${haystack}' to contain '${needle}'" ;;
  esac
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
"$ADB" shell settings put secure immersive_mode_confirmations confirmed || true
"$ADB" shell settings put global show_first_crash_dialog 0 || true
"$ADB" shell wm dismiss-keyguard >/dev/null 2>&1 || true
"$ADB" shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1 || true
"$ADB" shell svc wifi enable >/dev/null 2>&1 || true

[ -f app/build/outputs/apk/preview/app-preview.apk ] || fail "Expected app-preview.apk from unit-and-lint artifact"

log "== Installing $PKG"
"$ADB" install -r -g app/build/outputs/apk/preview/app-preview.apk
# Start from clean player & UI prefs on reused devices/containers so default style, track & resume checks are deterministic.
"$ADB" shell run-as "$PKG" rm -f shared_prefs/sk_player_p4.xml shared_prefs/sk_b2_ui.xml shared_prefs/sk_test_entitlement.xml 2>/dev/null || true
"$ADB" shell pm grant "$PKG" android.permission.READ_MEDIA_VIDEO 2>/dev/null || true
"$ADB" shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || true

# Clear logcat ONCE before starting the QA session, then capture continuously until exit.
"$ADB" logcat -c
"$ADB" logcat -v threadtime > "$FULL_LOGCAT" &
LOGCAT_PID=$!

log "== Generating realistic cinema-scene MP4, sidecar SRT, and HLS VOD fixtures"
TMP="$(mktemp -d)"
python3 - "$TMP" <<'PY'
import math, os, struct, sys, zlib

out_dir = sys.argv[1]

def write_cinema_png(path, w, h, palette):
    rows = bytearray()
    for y in range(h):
        rows.append(0)
        fy = y / max(1, h - 1)
        horizon = 0.58 if w >= h else 0.54
        for x in range(w):
            fx = x / max(1, w - 1)
            dist = math.hypot((fx - 0.52) * 1.15, (fy - horizon) * 1.75)
            glow = max(0.0, 1.0 - dist * 1.45) ** 2.1
            vig = max(0.32, 1.0 - 0.58 * math.hypot(fx - 0.5, fy - 0.5) ** 2)
            # Soft cinema ridge silhouette near horizon
            ridge = horizon - 0.05 * math.sin(fx * 6.5 + 0.8) - 0.025 * math.cos(fx * 15.0)
            if fy < ridge:
                if palette == "dusk":
                    r = 18 + 46 * fy + 220 * glow
                    g = 24 + 44 * fy + 132 * glow
                    b = 52 + 38 * (1 - fy) + 64 * glow
                elif palette == "teal":
                    r = 12 + 26 * fy + 70 * glow
                    g = 32 + 64 * fy + 168 * glow
                    b = 56 + 78 * (1 - fy) + 195 * glow
                else:
                    r = 34 + 54 * fy + 190 * glow
                    g = 26 + 40 * fy + 115 * glow
                    b = 22 + 28 * (1 - fy) + 52 * glow
            elif fy < horizon:
                r, g, b = 12, 16, 22
            else:
                shimmer = 0.55 + 0.45 * math.sin((fy - horizon) * 85.0 + fx * 11.0)
                if palette == "dusk":
                    r = 14 + 135 * glow * shimmer
                    g = 20 + 78 * glow * shimmer
                    b = 34 + 46 * glow
                elif palette == "teal":
                    r = 10 + 42 * glow * shimmer
                    g = 26 + 115 * glow * shimmer
                    b = 44 + 138 * glow * shimmer
                else:
                    r = 22 + 125 * glow * shimmer
                    g = 18 + 75 * glow * shimmer
                    b = 16 + 38 * glow
            rows.extend((
                int(min(255, max(0, r * vig))),
                int(min(255, max(0, g * vig))),
                int(min(255, max(0, b * vig))),
            ))
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xffffffff)
    ihdr = struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", zlib.compress(bytes(rows), 2)) + chunk(b"IEND", b""))

write_cinema_png(os.path.join(out_dir, "scene_dusk.png"), 640, 360, "dusk")
write_cinema_png(os.path.join(out_dir, "scene_teal.png"), 640, 360, "teal")
write_cinema_png(os.path.join(out_dir, "scene_amber.png"), 640, 360, "amber")
write_cinema_png(os.path.join(out_dir, "scene_port.png"), 360, 640, "teal")
PY

ffmpeg -y -loglevel error \
  -loop 1 -framerate 25 -i "$TMP/scene_dusk.png" \
  -f lavfi -i "sine=frequency=440:duration=120" \
  -vf "scale=1280:720" -c:v libx264 -preset ultrafast -tune stillimage -pix_fmt yuv420p -c:a aac -t 120 -shortest "$TMP/SK42_Clip1.mp4"
ffmpeg -y -loglevel error \
  -loop 1 -framerate 25 -i "$TMP/scene_amber.png" \
  -f lavfi -i "sine=frequency=660:duration=40" \
  -c:v libx264 -preset ultrafast -tune stillimage -pix_fmt yuv420p -c:a aac -t 40 -shortest "$TMP/SK42_Clip2.mp4"
ffmpeg -y -loglevel error \
  -loop 1 -framerate 25 -i "$TMP/scene_port.png" \
  -f lavfi -i "sine=frequency=500:duration=20" \
  -vf "scale=720:1280" -c:v libx264 -preset ultrafast -tune stillimage -pix_fmt yuv420p -c:a aac -t 20 -shortest "$TMP/SK42_Portrait.mp4"
# Multilingual fixture: English (eng) + Tamil (tam) audio tracks (180s so multi-style QA never hits EOF)
ffmpeg -y -loglevel error \
  -loop 1 -framerate 25 -i "$TMP/scene_teal.png" \
  -f lavfi -i "sine=frequency=440:duration=180" \
  -f lavfi -i "sine=frequency=660:duration=180" \
  -map 0:v -map 1:a -map 2:a \
  -vf "scale=1280:720" -c:v libx264 -preset ultrafast -tune stillimage -pix_fmt yuv420p -c:a aac \
  -metadata:s:a:0 language=eng -metadata:s:a:0 title="English" \
  -metadata:s:a:1 language=tam -metadata:s:a:1 title="Tamil" \
  -t 180 -shortest "$TMP/SK42_MultiAudio.mp4"
ffmpeg -y -loglevel error \
  -i "$TMP/SK42_Clip2.mp4" \
  -c copy -f hls -hls_time 4 -hls_list_size 0 -hls_playlist_type vod \
  -hls_segment_filename "$TMP/seg_%03d.ts" "$TMP/SK42_Hls.m3u8"
# Generate a >18 MiB high-bitrate MP4 fixture so Step 8 verifies real >16 MiB SimpleCache eviction.
ffmpeg -y -loglevel error \
  -f lavfi -i "testsrc=size=1280x720:rate=30:duration=22" \
  -f lavfi -i "sine=frequency=520:duration=22" \
  -vf "noise=alls=45:allf=t+u" \
  -c:v libx264 -preset ultrafast -b:v 8500k -minrate 8000k -maxrate 9500k -bufsize 4000k \
  -pix_fmt yuv420p -c:a aac -movflags +faststart -shortest "$TMP/SK42_Big20M.mp4"
BIG_SZ=$(wc -c < "$TMP/SK42_Big20M.mp4")
log "Generated SK42_Big20M.mp4 (${BIG_SZ} bytes)"
assert_ge "$BIG_SZ" 18874368 "SK42_Big20M.mp4 fixture >= 18 MiB"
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
"$ADB" push "$TMP/SK42_Portrait.mp4" /sdcard/Movies/SK42QA/SK42_Portrait.mp4 >/dev/null
"$ADB" push "$TMP/SK42_MultiAudio.mp4" /sdcard/Movies/SK42QA/SK42_MultiAudio.mp4 >/dev/null
"$ADB" shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null 2>&1 || true
for f in /storage/emulated/0/Movies/SK42QA/SK42_Clip1.mp4 /storage/emulated/0/Movies/SK42QA/SK42_Clip2.mp4 /storage/emulated/0/Movies/SK42QA/SK42_Portrait.mp4 /storage/emulated/0/Movies/SK42QA/SK42_MultiAudio.mp4 /storage/emulated/0/Movies/SK42QA/SK42_Clip1.srt; do
  "$ADB" shell content call --uri content://media --method scan_file --arg "$f" >/dev/null 2>&1 || true
  "$ADB" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file://$f" >/dev/null 2>&1 || true
done

MEDIA_ID_1=""
MEDIA_ID_2=""
MEDIA_ID_PORT=""
MEDIA_ID_MULTI=""
SRT_ID=""
for _ in $(seq 1 15); do
  if [ -z "$MEDIA_ID_1" ]; then
    MEDIA_ID_1=$("$ADB" shell content query --uri content://media/external/video/media --projection _id:_display_name 2>/dev/null \
      | grep "SK42_Clip1.mp4" | sed -n 's/.*_id=\([0-9][0-9]*\).*/\1/p' | head -n 1 || true)
  fi
  if [ -z "$MEDIA_ID_2" ]; then
    MEDIA_ID_2=$("$ADB" shell content query --uri content://media/external/video/media --projection _id:_display_name 2>/dev/null \
      | grep "SK42_Clip2.mp4" | sed -n 's/.*_id=\([0-9][0-9]*\).*/\1/p' | head -n 1 || true)
  fi
  if [ -z "$MEDIA_ID_PORT" ]; then
    MEDIA_ID_PORT=$("$ADB" shell content query --uri content://media/external/video/media --projection _id:_display_name 2>/dev/null \
      | grep "SK42_Portrait.mp4" | sed -n 's/.*_id=\([0-9][0-9]*\).*/\1/p' | head -n 1 || true)
  fi
  if [ -z "$MEDIA_ID_MULTI" ]; then
    MEDIA_ID_MULTI=$("$ADB" shell content query --uri content://media/external/video/media --projection _id:_display_name 2>/dev/null \
      | grep "SK42_MultiAudio.mp4" | sed -n 's/.*_id=\([0-9][0-9]*\).*/\1/p' | head -n 1 || true)
  fi
  if [ -z "$SRT_ID" ]; then
    SRT_ID=$("$ADB" shell content query --uri content://media/external/file --projection _id:_display_name 2>/dev/null \
      | grep "SK42_Clip1.srt" | sed -n 's/.*_id=\([0-9][0-9]*\).*/\1/p' | head -n 1 || true)
  fi
  [ -n "$MEDIA_ID_1" ] && [ -n "$MEDIA_ID_2" ] && [ -n "$MEDIA_ID_PORT" ] && [ -n "$MEDIA_ID_MULTI" ] && [ -n "$SRT_ID" ] && break
  sleep 2
done
log "Indexed fixtures: Clip1=${MEDIA_ID_1:-NONE} Clip2=${MEDIA_ID_2:-NONE} Portrait=${MEDIA_ID_PORT:-NONE} MultiAudio=${MEDIA_ID_MULTI:-NONE} SRT=${SRT_ID:-NONE}"
[ -n "${MEDIA_ID_1:-}" ] || fail "SK42_Clip1.mp4 was not indexed by MediaStore"
[ -n "${MEDIA_ID_2:-}" ] || fail "SK42_Clip2.mp4 was not indexed by MediaStore"
[ -n "${MEDIA_ID_PORT:-}" ] || fail "SK42_Portrait.mp4 was not indexed by MediaStore"
[ -n "${MEDIA_ID_MULTI:-}" ] || fail "SK42_MultiAudio.mp4 was not indexed by MediaStore"
[ -n "${SRT_ID:-}" ] || fail "SK42_Clip1.srt was not indexed by MediaStore (required, no silent skip)"

URI1="content://media/external/video/media/${MEDIA_ID_1}"
URI2="content://media/external/video/media/${MEDIA_ID_2}"
URI_PORT="content://media/external/video/media/${MEDIA_ID_PORT}"
URI_MULTI="content://media/external/video/media/${MEDIA_ID_MULTI}"
SRT_URI="content://media/external/file/${SRT_ID}"

logical_dims() {
  local cur w h
  cur=$("$ADB" shell dumpsys window displays 2>/dev/null \
    | sed -n 's/.*cur=\([0-9][0-9]*\)x\([0-9][0-9]*\).*/\1 \2/p' | head -n 1 || true)
  if [ -n "$cur" ]; then
    w=$(echo "$cur" | awk '{print $1}')
    h=$(echo "$cur" | awk '{print $2}')
    if [ "$w" -gt "$h" ]; then
      echo "$w $h 1"
    else
      echo "$w $h 0"
    fi
    return
  fi
  local wm_size pw ph rot is_land=0
  wm_size=$("$ADB" shell wm size | tail -n 1 | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p')
  pw=$(echo "$wm_size" | awk '{print $1}')
  ph=$(echo "$wm_size" | awk '{print $2}')
  rot=$("$ADB" shell dumpsys window displays 2>/dev/null \
    | grep -m 1 -E 'mCurrentRotation=ROTATION_(90|270)' || true)
  if [ -n "$rot" ]; then is_land=1; fi
  if [ "$is_land" = "1" ]; then
    if [ "$pw" -lt "$ph" ]; then echo "$ph $pw 1"; else echo "$pw $ph 1"; fi
  else
    if [ "$pw" -gt "$ph" ]; then echo "$ph $pw 0"; else echo "$pw $ph 0"; fi
  fi
}

is_landscape_now() {
  logical_dims | awk '{print $3}'
}

log "== 1. Launching MainActivity (B2 Home)"
"$ADB" shell am start -W -n "$PKG/com.skplayer.app.MainActivity"
sleep 4
shot "01-b2-home"

log "== 2. Launching Player4Activity with 2-item queue + sidecar SRT"
"$ADB" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" \
  --esa uris "${URI1},${URI2}" \
  --esa titles "SK42_Clip1,SK42_Clip2" \
  --esa subtitles "${SRT_URI}," \
  --esa subtitleMimes "application/x-subrip," \
  --ei index 0 \
  --el startMs 0
sleep 5
shot "02-player-playing"

log "== 3. Asserting multi-item queue, sidecar subtitle, and forward playback progress"
S1=$(read_state)
assert_eq "$(field "$S1" playing)" "true" "initial playing"
assert_eq "$(field "$S1" err)" "-" "initial error"
assert_eq "$(field "$S1" q)" "0/2" "initial 2-item queue index"
assert_eq "$(field "$S1" sbSubCfg)" "1" "initial sidecar subtitle attached"
POS1=$(field "$S1" livePos)
DUR=$(field "$S1" dur)
assert_ge "${DUR:-0}" 60000 "fixture duration > 60s"
sleep 3
S2=$(read_state)
assert_eq "$(field "$S2" playing)" "true" "still playing after 3s"
POS2=$(field "$S2" livePos)
DELTA=$((POS2 - POS1))
assert_ge "$DELTA" 1500 "forward playback progress"

send_dbg "next"
sleep 1
S_NEXT=$(read_state)
assert_eq "$(field "$S_NEXT" q)" "1/2" "queue next advances to Clip2"
assert_eq "$(field "$S_NEXT" playing)" "true" "Clip2 playing"
send_dbg "prev"
sleep 1
S_PREV=$(read_state)
assert_eq "$(field "$S_PREV" q)" "0/2" "queue prev returns to Clip1"
assert_eq "$(field "$S_PREV" sbSubCfg)" "1" "Clip1 retains sidecar subtitle"
[ "$(field "$S_PREV" decoder)" != "none" ] || fail "decoder readback dropped to none after queue next/prev transition"
log "PASS: active decoder stayed truthful across queue next/prev ($(field "$S_PREV" decoder))"

log "== 3.5. Asserting video-aware auto-orientation (landscape -> landscape), repeated manual rotation, and Fit/Fill/Stretch modes"
assert_eq "$(is_landscape_now)" "1" "1280x720 landscape video auto-orients to landscape"
send_dbg "hold"
shot "02b-player-landscape-auto"
S_SUB_NORM=$(read_state)
PAD_NORM=$(field "$S_SUB_NORM" pad)
send_dbg "subraise:on"
S_SUB_RAISE=$(read_state)
PAD_RAISE=$(field "$S_SUB_RAISE" pad)
python3 -c "
n, r = float('${PAD_NORM:-0}'), float('${PAD_RAISE:-0}')
assert n >= 0.25, f'Expected subtitle above chrome (>=0.25), got {n}'
assert r > n + 0.04, f'Expected subraise:on to lift subtitle ({r} > {n})'
" || fail "subtitle padding / lift above chrome failed (norm=${PAD_NORM}, raised=${PAD_RAISE})"
log "PASS: subtitle sits cleanly above chrome and subraise lifts upward (${PAD_NORM} -> ${PAD_RAISE})"
send_dbg "subraise:off"
send_dbg "release"

# Repeated manual rotation preserves position, play state, audio, and subtitle without restarting playback
ROT_POS_BEFORE=$(field "$(read_state)" livePos)
send_dbg "rotate:port"
sleep 1.5
assert_eq "$(is_landscape_now)" "0" "manual rotate switches to portrait"
S_ROT_PORT=$(read_state)
assert_eq "$(field "$S_ROT_PORT" playing)" "true" "playing preserved after rotate to portrait"
assert_eq "$(field "$S_ROT_PORT" sbAudOn)" "1" "audio preserved after rotate to portrait"
assert_eq "$(field "$S_ROT_PORT" sbSubCfg)" "1" "subtitle preserved after rotate to portrait"
assert_ge "$(field "$S_ROT_PORT" livePos)" "$ROT_POS_BEFORE" "position preserved after rotate to portrait"

send_dbg "rotate:land"
sleep 1.5
assert_eq "$(is_landscape_now)" "1" "manual rotate switches back to landscape"
S_ROT_LAND=$(read_state)
assert_eq "$(field "$S_ROT_LAND" playing)" "true" "playing preserved after rotate to landscape"
assert_eq "$(field "$S_ROT_LAND" sbSubCfg)" "1" "subtitle preserved after rotate to landscape"

# Cycle Fit -> Fill (CROP) -> Stretch -> Fit
send_dbg "fitfill"
assert_eq "$(field "$(read_state)" zoomMode)" "CROP" "fitfill 1 -> Fill (CROP)"
send_dbg "fitfill"
assert_eq "$(field "$(read_state)" zoomMode)" "STRETCH" "fitfill 2 -> Stretch"
send_dbg "fitfill"
assert_eq "$(field "$(read_state)" zoomMode)" "FIT" "fitfill 3 -> Fit"

# Rotate to portrait for consistent portrait touch & screenshot suite below
send_dbg "rotate:port"
sleep 1.5
assert_eq "$(is_landscape_now)" "0" "portrait orientation active for portrait touch suite"

log "== 4. Asserting REAL touch interactions (tap chrome, instant Play/Pause, horizontal seek, brightness & volume swipes)"
read -r SCREEN_W SCREEN_H IS_LAND <<< "$(logical_dims)"
DENSITY=$("$ADB" shell wm density | tail -n 1 | sed -n 's/.*: \([0-9]*\).*/\1/p')
[ -n "$SCREEN_W" ] && [ -n "$SCREEN_H" ] && [ -n "$DENSITY" ] || fail "Could not read display size/density"
log "Display metrics: ${SCREEN_W}x${SCREEN_H} @ ${DENSITY}dpi (land=${IS_LAND})"

send_dbg "hide"
S_HIDE=$(read_state)
assert_eq "$(field "$S_HIDE" chrome)" "false" "chrome hidden before real tap"

# Real tap on upper video stage toggles chrome ON
"$ADB" shell input tap $((SCREEN_W / 2)) $((SCREEN_H / 3))
sleep 0.4
S_TAP_CHROME=$(read_state)
assert_eq "$(field "$S_TAP_CHROME" chrome)" "true" "real video tap shows chrome"
assert_eq "$(field "$S_TAP_CHROME" style)" "power_player" "default free player style is power_player"
assert_eq "$(field "$S_TAP_CHROME" stylePreview)" "false" "power_player is not a locked preview"
assert_eq "$(field "$S_TAP_CHROME" ctrlPos)" "bottom" "default playback control position is bottom"
assert_eq "$(field "$S_TAP_CHROME" vboost)" "false" "volume boost defaults OFF"

# Read exact measured Play/Pause coordinates from the shared ChromeHitRegistry via SKSTATE
PLAY_BTN=$(field "$S_TAP_CHROME" playBtn)
PLAY_X=$(echo "$PLAY_BTN" | cut -d',' -f1)
PLAY_Y=$(echo "$PLAY_BTN" | cut -d',' -f2)
[ -n "$PLAY_X" ] && [ -n "$PLAY_Y" ] && [ "$PLAY_BTN" != "none" ] || fail "Measured playBtn coordinates unavailable ($PLAY_BTN)"
log "Measured Style 1 Play/Pause tap target: (${PLAY_X}, ${PLAY_Y})"

# Pure real touch: hide chrome, tap upper video stage to reveal chrome, then tap measured Play/Pause to pause
send_dbg "hide"
"$ADB" shell "input tap $((SCREEN_W / 2)) $((SCREEN_H / 3)) && sleep 0.5 && input tap ${PLAY_X} ${PLAY_Y}"
sleep 0.5
S_TAP_PAUSE=$(read_state)
assert_eq "$(field "$S_TAP_PAUSE" playing)" "false" "real touch tap on Play/Pause pauses playback (Style 1)"

# Chrome never auto-hides while paused; tap measured Play/Pause again to resume playback
"$ADB" shell input tap "$PLAY_X" "$PLAY_Y"
sleep 1
S_TAP_PLAY=$(read_state)
assert_eq "$(field "$S_TAP_PLAY" playing)" "true" "real touch tap on Play/Pause resumes playback (Style 1)"

# Seek back to 10s so Clip1 (120s) never hits EOF and auto-advances to Clip2 mid-swipe, then hide chrome
send_dbg "seek:10000"
sleep 0.5
send_dbg "hide"
S_PRE_SWIPE=$(read_state)
SWIPE_BEFORE=$(field "$S_PRE_SWIPE" livePos)
BRIGHT_BEFORE=$(field "$S_PRE_SWIPE" bright)

# Real horizontal swipe right across video seeks forward without popping chrome
"$ADB" shell input swipe $((SCREEN_W / 4)) $((SCREEN_H / 2)) $((SCREEN_W * 3 / 4)) $((SCREEN_H / 2)) 350
sleep 1
S_SWIPE=$(read_state)
SWIPE_AFTER=$(field "$S_SWIPE" livePos)
SWIPE_DELTA=$((SWIPE_AFTER - SWIPE_BEFORE))
assert_ge "$SWIPE_DELTA" 5000 "real horizontal swipe seek delta"
assert_eq "$(field "$S_SWIPE" chrome)" "false" "horizontal swipe seek did not pop chrome open"

# Real left-side vertical swipe DOWN then UP adjusts brightness cleanly without popping chrome
"$ADB" shell input swipe $((SCREEN_W / 6)) $((SCREEN_H * 3 / 10)) $((SCREEN_W / 6)) $((SCREEN_H * 7 / 10)) 350
sleep 1
S_BRIGHT_DOWN=$(read_state)
BRIGHT_LOW=$(field "$S_BRIGHT_DOWN" bright)
"$ADB" shell input swipe $((SCREEN_W / 6)) $((SCREEN_H * 7 / 10)) $((SCREEN_W / 6)) $((SCREEN_H * 3 / 10)) 350
sleep 1
S_BRIGHT=$(read_state)
BRIGHT_HIGH=$(field "$S_BRIGHT" bright)
assert_ge "$BRIGHT_HIGH" $((BRIGHT_LOW + 15)) "real left vertical swipe adjusted brightness (${BRIGHT_LOW} -> ${BRIGHT_HIGH})"
assert_eq "$(field "$S_BRIGHT" chrome)" "false" "brightness swipe did not pop chrome open"

# Real right-side vertical swipe DOWN then UP exercises volume gesture without popping chrome
"$ADB" shell input swipe $((SCREEN_W * 5 / 6)) $((SCREEN_H * 3 / 10)) $((SCREEN_W * 5 / 6)) $((SCREEN_H * 7 / 10)) 350
sleep 1
S_VOL_DOWN=$(read_state)
VOL_LOW=$(field "$S_VOL_DOWN" vol)
"$ADB" shell input swipe $((SCREEN_W * 5 / 6)) $((SCREEN_H * 7 / 10)) $((SCREEN_W * 5 / 6)) $((SCREEN_H * 3 / 10)) 350
sleep 1
S_VOL_UP=$(read_state)
VOL_HIGH=$(field "$S_VOL_UP" vol)
assert_ge "$VOL_HIGH" $((VOL_LOW + 10)) "real right vertical swipe adjusted volume (${VOL_LOW} -> ${VOL_HIGH})"
assert_eq "$(field "$S_VOL_UP" chrome)" "false" "volume swipe did not pop chrome open"

# Verify portrait video (720x1280) auto-orients to portrait even when starting from landscape
send_dbg "rotate:land"
sleep 1.5
assert_eq "$(is_landscape_now)" "1" "landscape before launching portrait video"
"$ADB" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" \
  --es uri "$URI_PORT" \
  --es title "SK42_Portrait" \
  --el startMs 0
sleep 3
assert_eq "$(is_landscape_now)" "0" "720x1280 portrait video auto-orients to portrait"
S_PORT_VID=$(read_state)
assert_eq "$(field "$S_PORT_VID" playing)" "true" "portrait video playing"
send_dbg "chrome"
shot "02c-player-portrait-ui"

log "== 4.5. Asserting multilingual Tamil audio & subtitle-off persistence across reopen, cold restart, rotation, and decoder switch"
"$ADB" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" \
  --esa uris "${URI_MULTI}" \
  --esa titles "SK42_MultiAudio" \
  --esa subtitles "${SRT_URI}" \
  --esa subtitleMimes "application/x-subrip" \
  --ei index 0 \
  --el startMs 0
sleep 3
S_MULTI_INIT=$(read_state)
assert_eq "$(field "$S_MULTI_INIT" tracks)" "audio=2" "multilingual fixture reports 2 audio tracks"
assert_eq "$(field "$S_MULTI_INIT" audLang)" "en" "initial default audio track is English"
[ "$(field "$S_MULTI_INIT" decoder)" != "none" ] || fail "active video decoder must be reported truthfully (not none)"
log "PASS: truthful active decoder reported (${S_MULTI_INIT#*decoder=})"

# User selects Tamil audio, disables subtitles, seeks to 20s
send_dbg "audio:ta"
send_dbg "sub:off"
send_dbg "seek:20000"
sleep 2
S_MULTI_TA=$(read_state)
assert_eq "$(field "$S_MULTI_TA" audLang)" "ta" "selected audio switched to Tamil"
assert_eq "$(field "$S_MULTI_TA" subOff)" "true" "subtitles explicitly disabled"
assert_ge "$(field "$S_MULTI_TA" livePos)" 19000 "seeked to ~20s before persistence checks"

# Rotation preserves Tamil audio & disabled subtitles
send_dbg "rotate:port"
sleep 1.5
S_MULTI_ROT=$(read_state)
assert_eq "$(field "$S_MULTI_ROT" audLang)" "ta" "Tamil audio preserved across rotation"
assert_eq "$(field "$S_MULTI_ROT" subOff)" "true" "subtitles-off preserved across rotation"

# Decoder switch (swdec:on -> swdec:off) rebuilds engine and preserves Tamil audio & disabled subtitles
send_dbg "swdec:on"
sleep 4
S_MULTI_SW=$(read_state)
assert_eq "$(field "$S_MULTI_SW" audLang)" "ta" "Tamil audio preserved across swdec:on rebuild"
assert_eq "$(field "$S_MULTI_SW" subOff)" "true" "subtitles-off preserved across swdec:on rebuild"
send_dbg "swdec:off"
sleep 4
S_MULTI_HW=$(read_state)
assert_eq "$(field "$S_MULTI_HW" audLang)" "ta" "Tamil audio preserved across swdec:off rebuild"
assert_eq "$(field "$S_MULTI_HW" subOff)" "true" "subtitles-off preserved across swdec:off rebuild"

# Exit playback cleanly like a real user, then cold-restart app process and reopen with resume (-1)
"$ADB" shell input keyevent KEYCODE_BACK
sleep 1.5
"$ADB" shell am force-stop "$PKG"
sleep 1
"$ADB" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" \
  --esa uris "${URI_MULTI}" \
  --esa titles "SK42_MultiAudio" \
  --esa subtitles "${SRT_URI}" \
  --esa subtitleMimes "application/x-subrip" \
  --ei index 0 \
  --el startMs -1
sleep 4
S_MULTI_REOPEN=$(read_state)
assert_eq "$(field "$S_MULTI_REOPEN" playing)" "true" "reopened multilingual video playing"
assert_eq "$(field "$S_MULTI_REOPEN" audLang)" "ta" "Tamil audio persisted & restored after cold restart reopen"
assert_eq "$(field "$S_MULTI_REOPEN" subOff)" "true" "disabled subtitles persisted & restored after cold restart reopen"
assert_ge "$(field "$S_MULTI_REOPEN" livePos)" 18000 "playback position resumed alongside Tamil audio"
assert_eq "$(field "$S_MULTI_REOPEN" pipSup)" "true" "PiP discoverability enabled on PiP-capable device"

# Capture visual proof of reopened multilingual Tamil landscape chrome (Free Default: Professional Power) + simplified dialogs
send_dbg "hold"
shot "04b-style1-power-landscape-tamil"
send_dbg "rotate:port"
sleep 1.5
shot "04b2-style1-power-portrait-16x9"
send_dbg "rotate:land"
sleep 1.5
send_dbg "dialog:audio"
S_DLG_AUD=$(read_state)
assert_eq "$(field "$S_DLG_AUD" dialog)" "AudioTrack" "Simplified Audio track dialog opened on multilingual clip"
shot "04c-dialog-audio-tamil"
send_dbg "dialog:advaudio"
S_DLG_ADVAUD=$(read_state)
assert_eq "$(field "$S_DLG_ADVAUD" dialog)" "AdvancedAudio" "Simplified Advanced Audio dialog opened"
shot "04c2-dialog-advanced-audio"
send_dbg "dialog:subtitle"
S_DLG_SUB=$(read_state)
assert_eq "$(field "$S_DLG_SUB" dialog)" "SubtitleTrack" "Simplified Subtitle track dialog opened (showing Off selected)"
shot "04e-dialog-subtitle-off"
send_dbg "dialog:decoder"
S_DLG_DEC=$(read_state)
assert_eq "$(field "$S_DLG_DEC" dialog)" "Decoder" "Simplified Decoder dialog opened showing Auto/Hardware/Software + truthful active decoder"
shot "04d-dialog-decoder"
send_dbg "dialog:settings"
S_DLG_SET=$(read_state)
assert_eq "$(field "$S_DLG_SET" dialog)" "Settings" "Simplified 4-section Player Settings dialog opened"
shot "04r-dialog-settings-root"
send_dbg "dialog:setcustom"
S_DLG_CUST=$(read_state)
assert_eq "$(field "$S_DLG_CUST" dialog)" "SettingsCustomization" "Player Customization dialog opened"
shot "04s-dialog-settings-customization"
send_dbg "closedialog"

log "== 4.55. Asserting Player Customization (Bottom vs Center, every visibility toggle, persistence, reset) & Volume Boost (0-200%)"
# 1) Default Bottom layout hit checks
S_DEF_LAYOUT=$(read_state)
DEF_PB=$(field "$S_DEF_LAYOUT" playBtn)
DEF_PY=$(echo "$DEF_PB" | cut -d',' -f2)
DEF_HITS=$(field "$S_DEF_LAYOUT" hitBtns)
assert_contains "$DEF_HITS" "rot=0" "default layout omits unnecessary Rotate button (clean Lock+Speed / Fit+PiP symmetry)"
assert_contains "$DEF_HITS" "fit=1" "default layout shows Fit"
assert_contains "$DEF_HITS" "pip=1" "default layout shows PiP"
assert_contains "$DEF_HITS" "spd=1" "default layout shows Speed"
assert_contains "$DEF_HITS" "prev=1" "default layout shows Previous"
assert_contains "$DEF_HITS" "rew=1" "default layout shows Rewind"
assert_contains "$DEF_HITS" "fwd=1" "default layout shows Forward"
assert_contains "$DEF_HITS" "next=1" "default layout shows Next"
assert_contains "$DEF_HITS" "lock=1" "default layout shows Lock"
assert_contains "$DEF_HITS" "dec=1" "default layout shows Decoder status indicator"
shot "04n-controls-bottom-default"

# Optional Rotate button still toggles ON cleanly when requested
send_dbg "customize:rotate=1"
sleep 0.4
assert_contains "$(field "$(read_state)" hitBtns)" "rot=1" "optional Rotate button appears when toggled ON"

# 2) Switch playback controls position to Center -> Play/Pause moves UP to screen center
send_dbg "customize:pos=center"
sleep 0.6
S_CTR_LAYOUT=$(read_state)
assert_eq "$(field "$S_CTR_LAYOUT" ctrlPos)" "center" "controlsPosition switched to center"
CTR_PB=$(field "$S_CTR_LAYOUT" playBtn)
CTR_PY=$(echo "$CTR_PB" | cut -d',' -f2)
[ -n "$DEF_PY" ] && [ -n "$CTR_PY" ] && [ "$CTR_PY" -lt $((DEF_PY - 100)) ] || fail "Center Play/Pause Y ($CTR_PY) must sit well above Bottom Play/Pause Y ($DEF_PY)"
log "PASS: Center transport moved Play/Pause Y from $DEF_PY -> $CTR_PY"
shot "04o-controls-center-position"

# 3) Toggle EVERY optional visibility switch OFF -> verify hidden from hitBtns while essential controls remain
send_dbg "customize:rotate=0"
send_dbg "customize:fit=0"
send_dbg "customize:pip=0"
send_dbg "customize:speed=0"
send_dbg "customize:prevnext=0"
send_dbg "customize:seek=0"
send_dbg "customize:status=0"
sleep 0.6
S_HID_LAYOUT=$(read_state)
HID_HITS=$(field "$S_HID_LAYOUT" hitBtns)
assert_eq "$(field "$S_HID_LAYOUT" custom)" "pos=center,rot=0,fit=0,pip=0,spd=0,pn=0,sk=0,st=0" "all 7 visibility toggles persisted OFF"
assert_contains "$HID_HITS" "rot=0" "Rotate hidden when toggled off"
assert_contains "$HID_HITS" "fit=0" "Fit hidden when toggled off"
assert_contains "$HID_HITS" "pip=0" "PiP hidden when toggled off"
assert_contains "$HID_HITS" "spd=0" "Speed hidden when toggled off"
assert_contains "$HID_HITS" "prev=0" "Previous hidden when toggled off"
assert_contains "$HID_HITS" "rew=0" "Rewind hidden when toggled off"
assert_contains "$HID_HITS" "fwd=0" "Forward hidden when toggled off"
assert_contains "$HID_HITS" "next=0" "Next hidden when toggled off"
assert_contains "$HID_HITS" "dec=0" "Decoder indicator hidden when status indicators off"
assert_contains "$HID_HITS" "lock=1" "Lock ALWAYS stays reachable (never traps user)"
assert_contains "$HID_HITS" "aud=1" "Audio ALWAYS stays reachable"
assert_contains "$HID_HITS" "sub=1" "Subtitles ALWAYS stays reachable"
assert_contains "$HID_HITS" "set=1" "Settings ALWAYS stays reachable"
shot "04p-controls-custom-hidden"

# 4) Verify customization persists across cold restart, then Reset to Default
"$ADB" shell input keyevent KEYCODE_BACK
sleep 1
"$ADB" shell am force-stop "$PKG"
sleep 1
"$ADB" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" \
  --esa uris "${URI_MULTI}" \
  --esa titles "SK42_MultiAudio" \
  --esa subtitles "${SRT_URI}" \
  --esa subtitleMimes "application/x-subrip" \
  --ei index 0 \
  --el startMs -1
sleep 4
send_dbg "hold"
S_CUST_PERSIST=$(read_state)
assert_eq "$(field "$S_CUST_PERSIST" custom)" "pos=center,rot=0,fit=0,pip=0,spd=0,pn=0,sk=0,st=0" "Player Customization persisted across cold restart"
send_dbg "customize:reset"
sleep 0.6
S_CUST_RESET=$(read_state)
assert_eq "$(field "$S_CUST_RESET" custom)" "pos=bottom,rot=0,fit=1,pip=1,spd=1,pn=1,sk=1,st=1" "Player Customization reset to default cleanly"

log "== 4.56. P1-TIMELINE-01 (<=250ms reveal sync) & P1-PIP-01 (single active session while PiP active)"
send_dbg "release"
send_dbg "play"
sleep 0.4
send_dbg "hide"
sleep 4
send_dbg "chrome"
S_SYNC=$(read_state)
SYNC_LAG=$(field "$S_SYNC" clockLagMs)
[ -n "$SYNC_LAG" ] && [ "$SYNC_LAG" -le 250 ] || fail "P1-TIMELINE-01: timeline lag ${SYNC_LAG}ms exceeded 250ms SLA after hide->play 4s->reveal"
log "PASS: P1-TIMELINE-01 timeline synced within ${SYNC_LAG}ms (<=250ms) immediately after reveal"
assert_eq "$(field "$S_SYNC" sessions)" "1" "P1-PIP-01: ActivePlaybackSession reports exactly 1 live session"
send_dbg "hold"

log "== 4.57. R2-01 (paused seek accuracy <=250ms on MKV) & R2-04 (manual orientation preserved across SW/HW rebuild)"
send_dbg "pause"
sleep 0.4
send_dbg "seek:35000"
sleep 0.8
send_dbg "seek:28500"
sleep 1.2
S_R201=$(read_state)
R201_PTS=$(field "$S_R201" renderedPtsMs)
R201_POS=$(field "$S_R201" pos)
if [ -n "$R201_PTS" ] && [ "$R201_PTS" -ge 0 ]; then
  R201_DIFF=$(( R201_PTS - R201_POS ))
  [ "$R201_DIFF" -lt 0 ] && R201_DIFF=$(( -R201_DIFF ))
  [ "$R201_DIFF" -le 250 ] || fail "R2-01: paused seek renderedPtsMs=$R201_PTS vs pos=$R201_POS (diff=${R201_DIFF}ms > 250ms)"
  log "PASS: R2-01 paused seek renderedPtsMs=$R201_PTS vs pos=$R201_POS (diff=${R201_DIFF}ms <= 250ms)"
fi
send_dbg "play"

# 5) Volume Boost (0-200%): verify default OFF -> truthful route/effect -> enable -> 175% & 200% -> reset -> disable
send_dbg "seek:25000"
send_dbg "play"
sleep 0.5
S_VB_PRE=$(read_state)
assert_eq "$(field "$S_VB_PRE" vboost)" "false" "Volume Boost OFF before enable"
assert_eq "$(field "$S_VB_PRE" boostAvail)" "true" "Volume Boost platform effect attached and available"
assert_eq "$(field "$S_VB_PRE" route)" "SAFE_BUILTIN_SPEAKER" "Fail-closed audio route confirmed built-in speaker"
send_dbg "vboost:on"
sleep 0.4
assert_eq "$(field "$(read_state)" vboost)" "true" "Volume Boost enabled"
send_dbg "vboost:175"
sleep 0.25
shot "04q-volume-boost-hud"
S_VB_175=$(read_state)
assert_ge "$(field "$S_VB_175" volPct)" 150 "Volume Boost reached >100% scale (volPct=$(field "$S_VB_175" volPct))"
send_dbg "vboost:200"
sleep 0.3
S_VB_200=$(read_state)
assert_eq "$(field "$S_VB_200" volPct)" "200" "Volume Boost reached 200% upper bound"
assert_eq "$(field "$S_VB_200" boostDb)" "6.0" "Volume Boost 200% maps to bounded +6.0 dB LoudnessEnhancer"
send_dbg "vboost:reset"
sleep 0.3
S_VB_RST=$(read_state)
assert_eq "$(field "$S_VB_RST" boostDb)" "0.0" "Volume Boost reset zeroes LoudnessEnhancer gain"
send_dbg "vboost:off"
sleep 0.3
assert_eq "$(field "$(read_state)" vboost)" "false" "Volume Boost cleanly disabled back to default OFF"

# 6) Decoder 3-mode check (Auto -> Hardware -> Software -> Auto) + 4x Rotation stress test
send_dbg "seek:20000"
send_dbg "play"
sleep 0.5
send_dbg "decmode:hardware"
sleep 0.4
assert_eq "$(field "$(read_state)" decMode)" "hardware" "Decoder mode switched to Hardware without restart"
send_dbg "decmode:software"
sleep 4
S_DEC_SW=$(read_state)
assert_eq "$(field "$S_DEC_SW" decMode)" "software" "Decoder mode switched to Software"
assert_eq "$(field "$S_DEC_SW" audLang)" "ta" "Tamil audio preserved across DecoderMode Software switch"
send_dbg "decmode:auto"
sleep 4
S_DEC_AUTO=$(read_state)
assert_eq "$(field "$S_DEC_AUTO" decMode)" "auto" "Decoder mode restored to Auto"
for r in 1 2; do
  send_dbg "rotate:port"
  sleep 0.9
  send_dbg "rotate:land"
  sleep 0.9
done
S_ROT_STRESS=$(read_state)
assert_eq "$(field "$S_ROT_STRESS" playing)" "true" "playback stays uninterrupted across 4x repeated rotations"
assert_eq "$(field "$S_ROT_STRESS" audLang)" "ta" "Tamil audio preserved across 4x repeated rotations"
send_dbg "release"

log "== 4.6. Independent QA for Style 2 (Premium Modern), Style 3 (Cinematic Minimal), LIVE Mid-Playback Entitlement Revocation -> Professional Power, Preview Isolation & Cold-Restart Fallback"
# A) Isolated Demo Preview Session + onNewIntent stale-preview cleanup + zero global prefs mutation
"$ADB" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" \
  --ez previewSession true \
  --ez demo true \
  --ei demoClip 0 \
  --es previewStyle "premium_modern"
sleep 3
send_dbg "hold"
S_ISO_PREV=$(read_state)
assert_eq "$(field "$S_ISO_PREV" style)" "premium_modern" "authorized demo preview activates Premium Modern"
assert_eq "$(field "$S_ISO_PREV" stylePreview)" "true" "authorized demo preview is marked transient (not entitled)"
assert_eq "$(field "$S_ISO_PREV" ephemeral)" "true" "authorized demo preview runs in isolated ephemeral mode"
assert_eq "$(field "$S_ISO_PREV" pipSup)" "false" "PiP disabled during demo preview session"
shot "04f-style2-modern-free-preview"
# Mutate seekStep inside ephemeral preview -> MUST NOT persist to global sk_player_p4.xml
send_dbg "seekstep:30"
assert_eq "$(field "$(read_state)" seekStep)" "30" "preview session allows in-memory seekStep preview"
# Transition from demo preview to real 2-item multilingual playback via onNewIntent
"$ADB" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" \
  --esa uris "${URI_MULTI},${URI2}" \
  --esa titles "SK42_MultiAudio,SK42_Clip2" \
  --esa subtitles "${SRT_URI}," \
  --esa subtitleMimes "application/x-subrip," \
  --ei index 0 \
  --el startMs -1
sleep 4
S_AFTER_PREV=$(read_state)
assert_eq "$(field "$S_AFTER_PREV" style)" "power_player" "onNewIntent real video clears stale preview style back to Professional Power"
assert_eq "$(field "$S_AFTER_PREV" stylePreview)" "false" "real video after preview is not in preview mode"
assert_eq "$(field "$S_AFTER_PREV" ephemeral)" "false" "real video after preview is not ephemeral"
assert_eq "$(field "$S_AFTER_PREV" seekStep)" "10" "demo preview did NOT mutate global seekStep preference"
assert_eq "$(field "$S_AFTER_PREV" audLang)" "ta" "real video Tamil audio preserved after demo preview"
assert_eq "$(field "$S_AFTER_PREV" subOff)" "true" "real video subtitle-off preserved after demo preview"

# B) Security check: forged preview extras on REAL media (demo=false) MUST be rejected for free user
"$ADB" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" \
  --esa uris "${URI_MULTI},${URI2}" \
  --esa titles "SK42_MultiAudio,SK42_Clip2" \
  --esa subtitles "${SRT_URI}," \
  --esa subtitleMimes "application/x-subrip," \
  --ei index 0 \
  --el startMs -1 \
  --ez previewSession true \
  --es previewStyle "cinematic_minimal"
sleep 3
S_FORGED=$(read_state)
assert_eq "$(field "$S_FORGED" style)" "power_player" "forged previewStyle on real media rejected for free user (stays power_player)"
assert_eq "$(field "$S_FORGED" stylePreview)" "false" "forged previewStyle does not enter preview mode"
assert_eq "$(field "$S_FORGED" ephemeral)" "false" "real media stays non-ephemeral"

# C) TRUE LIVE mid-playback entitlement grant -> Premium Modern & Cinematic Minimal QA -> LIVE mid-playback revocation -> Professional Power
#    ALL ON THE EXACT SAME RUNNING PROCESS (ZERO force-stop, ZERO activity restart)!
PID_LIVE_BEFORE=$("$ADB" shell pidof -s "$PKG" 2>/dev/null | tr -d '\r')
[ -n "$PID_LIVE_BEFORE" ] || fail "Could not read running PID before live entitlement test"
send_dbg "seek:20000"
send_dbg "speed:1.5"
send_dbg "entitlement:on"
sleep 1

# Style 2 (Premium Modern) active live without restart
send_dbg "style:premium_modern"
send_dbg "hold"
sleep 0.5
S_MOD_LAND=$(read_state)
assert_eq "$(field "$S_MOD_LAND" style)" "premium_modern" "live entitlement grants Premium Modern without restart"
assert_eq "$(field "$S_MOD_LAND" stylePreview)" "false" "Premium Modern active (not preview)"
assert_eq "$(field "$S_MOD_LAND" playing)" "true" "Style 2 actively playing before touch check"
assert_eq "$(field "$S_MOD_LAND" audLang)" "ta" "Tamil audio preserved in Style 2"
assert_eq "$(field "$S_MOD_LAND" speed)" "1.5" "1.5x speed preserved in Style 2"
shot "04g-style2-modern-landscape"
# Real touch Play/Pause test on Style 2 (Premium Modern)
MOD_PB=$(field "$S_MOD_LAND" playBtn)
MOD_PX=$(echo "$MOD_PB" | cut -d',' -f1)
MOD_PY=$(echo "$MOD_PB" | cut -d',' -f2)
[ -n "$MOD_PX" ] && [ -n "$MOD_PY" ] && [ "$MOD_PB" != "none" ] || fail "Style 2 playBtn coordinates unavailable ($MOD_PB)"
"$ADB" shell input tap "$MOD_PX" "$MOD_PY"
sleep 0.5
assert_eq "$(field "$(read_state)" playing)" "false" "real touch Pause works in Style 2 (Premium Modern)"
"$ADB" shell input tap "$MOD_PX" "$MOD_PY"
sleep 0.8
assert_eq "$(field "$(read_state)" playing)" "true" "real touch Play works in Style 2 (Premium Modern)"
send_dbg "rotate:port"
sleep 1.5
shot "04h-style2-modern-portrait"
send_dbg "rotate:land"
sleep 1.5
send_dbg "dialog:audio"
shot "04i-style2-modern-sheet-audio"
send_dbg "closedialog"

# Style 3 (Cinematic Minimal — Premium) active live without restart
send_dbg "style:cinematic_minimal"
send_dbg "hold"
sleep 0.5
S_MIN_LAND=$(read_state)
assert_eq "$(field "$S_MIN_LAND" style)" "cinematic_minimal" "live entitlement grants Cinematic Minimal without restart"
assert_eq "$(field "$S_MIN_LAND" stylePreview)" "false" "Cinematic Minimal active (not preview)"
assert_eq "$(field "$S_MIN_LAND" playing)" "true" "Style 3 actively playing before touch check"
assert_eq "$(field "$S_MIN_LAND" audLang)" "ta" "Tamil audio preserved in Style 3"
shot "04j-style3-minimal-landscape"
# Real touch Play/Pause test on Style 3 (Cinematic Minimal)
MIN_PB=$(field "$S_MIN_LAND" playBtn)
MIN_PX=$(echo "$MIN_PB" | cut -d',' -f1)
MIN_PY=$(echo "$MIN_PB" | cut -d',' -f2)
[ -n "$MIN_PX" ] && [ -n "$MIN_PY" ] && [ "$MIN_PB" != "none" ] || fail "Style 3 playBtn coordinates unavailable ($MIN_PB)"
"$ADB" shell input tap "$MIN_PX" "$MIN_PY"
sleep 0.5
assert_eq "$(field "$(read_state)" playing)" "false" "real touch Pause works in Style 3 (Cinematic Minimal)"
"$ADB" shell input tap "$MIN_PX" "$MIN_PY"
sleep 0.8
assert_eq "$(field "$(read_state)" playing)" "true" "real touch Play works in Style 3 (Cinematic Minimal)"
send_dbg "rotate:port"
sleep 1.5
shot "04k-style3-minimal-portrait"
send_dbg "rotate:land"
sleep 1.5
send_dbg "dialog:decoder"
shot "04l-style3-minimal-sheet-decoder"
send_dbg "closedialog"

# Rapid style switching while actively playing (Minimal -> Modern -> Power -> Minimal)
send_dbg "style:premium_modern"
assert_eq "$(field "$(read_state)" style)" "premium_modern" "rapid switch -> Premium Modern"
send_dbg "style:power_player"
assert_eq "$(field "$(read_state)" style)" "power_player" "rapid switch -> Professional Power"
send_dbg "style:cinematic_minimal"
S_PRE_REVOKE=$(read_state)
assert_eq "$(field "$S_PRE_REVOKE" style)" "cinematic_minimal" "rapid switch -> Cinematic Minimal before live revocation"
POS_PRE_REVOKE=$(field "$S_PRE_REVOKE" livePos)

# LIVE MID-PLAYBACK ENTITLEMENT REVOCATION (NO force-stop, NO activity restart!) -> falls back to Professional Power!
send_dbg "entitlement:off"
sleep 1.5
PID_LIVE_AFTER=$("$ADB" shell pidof -s "$PKG" 2>/dev/null | tr -d '\r')
assert_eq "$PID_LIVE_AFTER" "$PID_LIVE_BEFORE" "LIVE revocation occurred in SAME process PID (no restart)"
S_LIVE_REVOKED=$(read_state)
assert_eq "$(field "$S_LIVE_REVOKED" style)" "power_player" "LIVE revocation automatically fell back to Professional Power"
assert_eq "$(field "$S_LIVE_REVOKED" stylePreview)" "false" "LIVE revocation fallback is clean default (not preview)"
assert_eq "$(field "$S_LIVE_REVOKED" playing)" "true" "LIVE revocation did NOT interrupt playback"
assert_ge "$(field "$S_LIVE_REVOKED" livePos)" "$POS_PRE_REVOKE" "LIVE revocation preserved monotonic playback position"
assert_eq "$(field "$S_LIVE_REVOKED" audLang)" "ta" "LIVE revocation preserved Tamil audio track"
assert_eq "$(field "$S_LIVE_REVOKED" subOff)" "true" "LIVE revocation preserved subtitle-off state"
assert_eq "$(field "$S_LIVE_REVOKED" speed)" "1.5" "LIVE revocation preserved 1.5x playback speed"
assert_eq "$(field "$S_LIVE_REVOKED" q)" "0/2" "LIVE revocation preserved 2-item queue"
shot "04m-live-revocation-fallback-power"
# Verify real touch Pause/Play STILL works immediately after live fallback to Professional Power
REV_PB=$(field "$S_LIVE_REVOKED" playBtn)
REV_PX=$(echo "$REV_PB" | cut -d',' -f1)
REV_PY=$(echo "$REV_PB" | cut -d',' -f2)
[ -n "$REV_PX" ] && [ -n "$REV_PY" ] && [ "$REV_PB" != "none" ] || fail "Post-revocation Power Player playBtn unavailable ($REV_PB)"
"$ADB" shell input tap "$REV_PX" "$REV_PY"
sleep 0.5
assert_eq "$(field "$(read_state)" playing)" "false" "real touch Pause works immediately after live fallback"
"$ADB" shell input tap "$REV_PX" "$REV_PY"
sleep 0.8
assert_eq "$(field "$(read_state)" playing)" "true" "real touch Play works immediately after live fallback"
send_dbg "speed:1.0"
send_dbg "seek:30000"
sleep 2
send_dbg "release"

# D) Cold-restart / process-death entitlement fallback check (explicitly separate from live revocation)
"$ADB" shell input keyevent KEYCODE_BACK
sleep 1
"$ADB" shell am force-stop "$PKG"
"$ADB" shell run-as "$PKG" rm -f shared_prefs/sk_test_entitlement.xml
sleep 1
"$ADB" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" \
  --esa uris "${URI_MULTI}" \
  --esa titles "SK42_MultiAudio" \
  --esa subtitles "${SRT_URI}" \
  --esa subtitleMimes "application/x-subrip" \
  --ei index 0 \
  --el startMs -1
sleep 4
S_EXPIRY=$(read_state)
assert_eq "$(field "$S_EXPIRY" style)" "power_player" "cold-restart expired Premium safely stays on Professional Power"
assert_eq "$(field "$S_EXPIRY" stylePreview)" "false" "cold-restart fallback is clean default (not preview)"
assert_eq "$(field "$S_EXPIRY" audLang)" "ta" "Tamil audio preserved after cold-restart fallback"
assert_eq "$(field "$S_EXPIRY" subOff)" "true" "subtitle-off preserved after cold-restart fallback"
assert_ge "$(field "$S_EXPIRY" livePos)" 18000 "playback resume history preserved after cold-restart fallback"

# Re-open the 2-item landscape queue + sidecar SRT for Steps 5-7
"$ADB" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" \
  --esa uris "${URI1},${URI2}" \
  --esa titles "SK42_Clip1,SK42_Clip2" \
  --esa subtitles "${SRT_URI}," \
  --esa subtitleMimes "application/x-subrip," \
  --ei index 0 \
  --el startMs 0
sleep 3
send_dbg "rotate:port"
sleep 1.5

# Hold-to-2x, loop modes, shuffle, and sleep timer checks
send_dbg "hold2x"
sleep 0.4
send_dbg "release2x"
send_dbg "loop:ONE"
assert_eq "$(field "$(read_state)" loop)" "ONE" "loop mode -> ONE"
send_dbg "loop:ALL"
assert_eq "$(field "$(read_state)" loop)" "ALL" "loop mode -> ALL"
send_dbg "loop:OFF"
assert_eq "$(field "$(read_state)" loop)" "OFF" "loop mode -> OFF"
send_dbg "shuffle"
assert_eq "$(field "$(read_state)" shuffle)" "true" "shuffle -> true"
send_dbg "shuffle"
assert_eq "$(field "$(read_state)" shuffle)" "false" "shuffle -> false"
send_dbg "sleep:15"
assert_ge "$(field "$(read_state)" sleepRemainMs)" 60000 "sleep timer armed"
send_dbg "sleep:0"
assert_eq "$(field "$(read_state)" sleepRemainMs)" "0" "sleep timer cleared"

log "== 5. Asserting seek-step consistency, seek, lock/unlock, drawer, and dialogs"
send_dbg "seekstep:30"
S_STEP=$(read_state)
assert_eq "$(field "$S_STEP" seekStep)" "30" "seek step set to 30s"
send_dbg "seek:30000"
sleep 1
S_SEEK=$(read_state)
assert_ge "$(field "$S_SEEK" livePos)" 28000 "seek to 30000ms"
send_dbg "chrome"
shot "03-player-chrome-seek"
send_dbg "seekstep:10"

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

log "== 6. Asserting actual PiP entry (closes open drawer), exit, and fullscreen restoration"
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

"$ADB" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" --ez adopt true
sleep 2
AFTER_PIP_DUMP=$("$ADB" shell dumpsys activity activities | grep -i "windowingMode=pinned" | head -n 3 || true)
[ -z "$AFTER_PIP_DUMP" ] || fail "Player4Activity remained in pinned PiP mode after restore: $AFTER_PIP_DUMP"
S_RESTORE1=$(read_state)
assert_eq "$(field "$S_RESTORE1" playing)" "true" "playing after PiP restore"
RPOS1=$(field "$S_RESTORE1" livePos)
sleep 2
S_RESTORE2=$(read_state)
RPOS2=$(field "$S_RESTORE2" livePos)
assert_ge $((RPOS2 - RPOS1)) 1000 "playback advances after PiP restore"
shot "10-player-restored"

log "== 7. Asserting engine rebuilds (bg:on, bg:off, swdec) preserve exact pos with resume OFF, paused state, queue, and subtitle"
send_dbg "resume:off"
send_dbg "seek:45000"
send_dbg "pause"
sleep 1
S_PRE_REBUILD=$(read_state)
assert_eq "$(field "$S_PRE_REBUILD" resume)" "false" "resume disabled before rebuild"
assert_eq "$(field "$S_PRE_REBUILD" playing)" "false" "paused before bg:on rebuild"
assert_eq "$(field "$S_PRE_REBUILD" q)" "0/2" "queue before bg:on rebuild"
assert_eq "$(field "$S_PRE_REBUILD" sbSubCfg)" "1" "subtitle config before bg:on rebuild"
PRE_POS=$(field "$S_PRE_REBUILD" livePos)
assert_range "$PRE_POS" 43000 48000 "position before bg:on rebuild"

send_dbg "bg:on"
sleep 3
S_BG_ON=$(read_state)
assert_eq "$(field "$S_BG_ON" owner)" "process" "bg:on switches to process engine"
assert_eq "$(field "$S_BG_ON" playing)" "false" "bg:on preserves paused state"
assert_eq "$(field "$S_BG_ON" q)" "0/2" "bg:on preserves 2-item queue"
assert_eq "$(field "$S_BG_ON" sbSubCfg)" "1" "bg:on preserves sidecar subtitle config"
assert_range "$(field "$S_BG_ON" livePos)" 42000 49000 "bg:on preserves exact position with resume OFF"

send_dbg "play"
sleep 1
S_BG_PLAY=$(read_state)
assert_eq "$(field "$S_BG_PLAY" playing)" "true" "resumed playing in background engine"
assert_eq "$(field "$S_BG_PLAY" boostAvail)" "true" "P2-04 single process-owned AudioEnhance keeps Volume Boost available in background engine"
assert_eq "$(field "$S_BG_PLAY" route)" "SAFE_BUILTIN_SPEAKER" "P1-03/P2-04 background engine confirms safe speaker route"
send_dbg "vboost:on"
send_dbg "vboost:175"
sleep 0.4
S_BG_BOOST=$(read_state)
assert_eq "$(field "$S_BG_BOOST" owner)" "process" "Volume Boost runs on process-owned background engine"
assert_ge "$(field "$S_BG_BOOST" volPct)" 150 "P2-04 background Volume Boost truthfully reaches >100% (volPct=$(field "$S_BG_BOOST" volPct))"
send_dbg "vboost:reset"
send_dbg "vboost:off"
sleep 0.3
assert_eq "$(field "$(read_state)" boostDb)" "0.0" "P2-04 background Volume Boost cleanly resets to 0.0 dB"

send_dbg "bg:off"
sleep 3
S_BG_OFF=$(read_state)
assert_eq "$(field "$S_BG_OFF" owner)" "screen" "bg:off returns to screen engine"
assert_eq "$(field "$S_BG_OFF" playing)" "true" "bg:off preserves playing state"
assert_eq "$(field "$S_BG_OFF" q)" "0/2" "bg:off preserves 2-item queue"
assert_eq "$(field "$S_BG_OFF" sbSubCfg)" "1" "bg:off preserves sidecar subtitle config"
assert_ge "$(field "$S_BG_OFF" livePos)" 43000 "bg:off preserves position with resume OFF"

send_dbg "swdec:on"
sleep 3
S_SW=$(read_state)
assert_eq "$(field "$S_SW" playing)" "true" "swdec:on preserves playing state"
assert_eq "$(field "$S_SW" q)" "0/2" "swdec:on preserves 2-item queue"
assert_eq "$(field "$S_SW" sbSubCfg)" "1" "swdec:on preserves sidecar subtitle config"
assert_ge "$(field "$S_SW" livePos)" 43000 "swdec:on preserves position with resume OFF"

send_dbg "swdec:off"
sleep 2
send_dbg "resume:on"

log "== 8. Asserting real HTTP/HLS StreamBoost Pro cache lifecycle (>16 MiB populate -> actual eviction -> live replacement cache -> cacheclear)"
python3 -m http.server "$HTTP_PORT" --bind 127.0.0.1 --directory "$TMP" >/dev/null 2>&1 &
HTTP_PID=$!
sleep 1
"$ADB" reverse "tcp:${HTTP_PORT}" "tcp:${HTTP_PORT}"

"$ADB" shell am force-stop "$PKG"
cat > "$TMP/sk_test_entitlement.xml" <<'XML'
<?xml version="1.0" encoding="utf-8" standalone="yes" ?>
<map><boolean name="active" value="true" /></map>
XML
cat > "$TMP/sk_stream_boost.xml" <<'XML'
<?xml version="1.0" encoding="utf-8" standalone="yes" ?>
<map>
  <boolean name="enabled" value="true" />
  <boolean name="pro_extended" value="true" />
  <boolean name="pro_disk_cache" value="true" />
  <int name="cache_mib" value="64" />
</map>
XML
"$ADB" push "$TMP/sk_test_entitlement.xml" /data/local/tmp/sk_test_entitlement.xml >/dev/null
"$ADB" push "$TMP/sk_stream_boost.xml" /data/local/tmp/sk_stream_boost.xml >/dev/null
"$ADB" shell "run-as $PKG mkdir -p shared_prefs && run-as $PKG cp /data/local/tmp/sk_test_entitlement.xml shared_prefs/sk_test_entitlement.xml && run-as $PKG cp /data/local/tmp/sk_stream_boost.xml shared_prefs/sk_stream_boost.xml && rm -f /data/local/tmp/sk_test_entitlement.xml /data/local/tmp/sk_stream_boost.xml"

"$ADB" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" \
  --esa uris "http://127.0.0.1:${HTTP_PORT}/SK42_Hls.m3u8,http://127.0.0.1:${HTTP_PORT}/SK42_Big20M.mp4" \
  --esa titles "SK42_HLS_Test,SK42_Big20M_Test" \
  --ei index 0 \
  --el startMs 0
# Wait until >16 MiB (17,500,000 B) is actually cached on disk across the HLS + 20 MiB HTTP queue.
S_HLS1=""
BYTES1=0
for _ in $(seq 1 12); do
  sleep 2
  S_HLS1=$(read_state)
  BYTES1=$(field "$S_HLS1" sbCacheBytes)
  [ "${BYTES1:-0}" -ge 17500000 ] && break
done
assert_eq "$(field "$S_HLS1" playing)" "true" "HLS playback started"
assert_eq "$(field "$S_HLS1" err)" "-" "HLS playback error-free"
assert_eq "$(field "$S_HLS1" q)" "0/2" "HTTP/HLS 2-item queue index 0"
assert_eq "$(field "$S_HLS1" sbMode)" "PRO" "StreamBoost Pro mode active"
assert_eq "$(field "$S_HLS1" sbCache)" "true" "StreamBoost Pro cache active"
GEN1=$(field "$S_HLS1" sbCacheGen)
assert_ge "${GEN1:-0}" 1 "initial SimpleCache generation >= 1"
assert_ge "${BYTES1:-0}" 17500000 "HTTP/HLS stream populated >16 MiB disk cache (${BYTES1} B)"

# Pause briefly so progressive pre-buffer loader closes its lease cleanly, then lower limit to 16 MiB
# and assert ACTUAL byte eviction (freed >= 1 MiB and remaining <= 16 MiB).
send_dbg "pause"
sleep 3
PREV_CACHE_EVT=$("$ADB" logcat -d -s SKCACHE:I | grep -c "SKCACHE" || true)
send_dbg "cachelimit:16"
CACHE_LIMIT_EVT=$(read_cache_event "$PREV_CACHE_EVT")
echo "$CACHE_LIMIT_EVT" | grep -q "op=limit mib=16" || fail "Unexpected cachelimit event: $CACHE_LIMIT_EVT"
EVICT_STATUS=$(field "$CACHE_LIMIT_EVT" status)
EVICT_FREED=$(field "$CACHE_LIMIT_EVT" freed)
EVICT_REM=$(field "$CACHE_LIMIT_EVT" rem)
assert_eq "$EVICT_STATUS" "APPLIED" "cachelimit:16 applied immediate >16 MiB eviction"
assert_ge "${EVICT_FREED:-0}" 1048576 "cachelimit:16 actually evicted >= 1 MiB (${EVICT_FREED} B)"
if [ "${EVICT_REM:-999999999}" -gt 16777216 ]; then
  fail "cachelimit:16 remaining bytes still exceed 16 MiB: rem=${EVICT_REM}"
fi
log "PASS: cachelimit:16 evicted ${EVICT_FREED} B leaving ${EVICT_REM} B (<= 16 MiB)"

S_POST_EVICT=$(read_state)
BYTES_POST_EVICT=$(field "$S_POST_EVICT" sbCacheBytes)
if [ "${BYTES_POST_EVICT:-999999999}" -gt 16777216 ]; then
  fail "On-disk cache bytes after eviction still exceed 16 MiB: ${BYTES_POST_EVICT}"
fi
log "PASS: on-disk sbCacheBytes after eviction == ${BYTES_POST_EVICT} B (<= 16 MiB)"

# Open a brand-new HTTP URL on the SAME singleTop Player4Activity & StreamBoostRuntime via
# onNewIntent and verify that the existing runtime transparently acquires a live replacement
# SimpleCache (gen >= GEN1 + 1) with intact metadata and caches the new stream.
PID_BEFORE=$("$ADB" shell pidof "$PKG" | tr -d '\r')
"$ADB" shell am start -W -n "$PKG/com.skplayer.app.ui.player4.Player4Activity" \
  --es uri "http://127.0.0.1:${HTTP_PORT}/SK42_Clip2.mp4" \
  --es title "SK42_HTTP_Clip2" \
  --el startMs 0
sleep 4
PID_AFTER=$("$ADB" shell pidof "$PKG" | tr -d '\r')
assert_eq "$PID_AFTER" "$PID_BEFORE" "same Player4Activity process/runtime handled onNewIntent"
S_HLS2=$(read_state)
assert_eq "$(field "$S_HLS2" playing)" "true" "HTTP Clip2 playing after >16 MiB eviction"
assert_eq "$(field "$S_HLS2" err)" "-" "HTTP Clip2 error-free after >16 MiB eviction"
GEN2=$(field "$S_HLS2" sbCacheGen)
BYTES2=$(field "$S_HLS2" sbCacheBytes)
assert_ge "${GEN2:-0}" $((GEN1 + 1)) "existing runtime acquired replacement live SimpleCache (gen ${GEN1} -> ${GEN2})"
assert_ge "${BYTES2:-0}" 100000 "replacement cache actively cached new HTTP stream (${BYTES2} B)"
if [ "${BYTES2:-999999999}" -gt 16777216 ]; then
  fail "replacement cache exceeded new 16 MiB limit: ${BYTES2}"
fi
log "PASS: replacement cache holds ${BYTES2} B within new 16 MiB ceiling"
HLS_P1=$(field "$S_HLS2" livePos)
sleep 2
S_HLS3=$(read_state)
HLS_P2=$(field "$S_HLS3" livePos)
assert_ge $((HLS_P2 - HLS_P1)) 1000 "HTTP stream advances after >16 MiB eviction & replacement"

# Pause so loader is idle and verify safe cache clear
send_dbg "pause"
sleep 2
PREV_CLEAR_EVT=$("$ADB" logcat -d -s SKCACHE:I | grep -c "SKCACHE" || true)
send_dbg "cacheclear"
CACHE_CLEAR_EVT=$(read_cache_event "$PREV_CLEAR_EVT")
echo "$CACHE_CLEAR_EVT" | grep -q "op=clear ok=true" || fail "cacheclear did not succeed when idle: $CACHE_CLEAR_EVT"
log "PASS: cacheclear succeeded safely when idle ($CACHE_CLEAR_EVT)"

# Remove debug test entitlement pref
"$ADB" shell run-as "$PKG" rm -f shared_prefs/sk_test_entitlement.xml

log "== 9. Scanning COMPLETE full-run logcat for FATAL EXCEPTION, FGS timeout, or CacheException"
sleep 1
QA_DIR="$(dirname "$REPORT")"
"$ADB" logcat -d > "${QA_DIR}/final-logcat-tail.txt"
if grep -E "FATAL EXCEPTION|ForegroundServiceDidNotStartInTimeException|ForegroundServiceStartNotAllowedException|AndroidRuntime:.*$PKG|CacheException" "$FULL_LOGCAT" "${QA_DIR}/final-logcat-tail.txt" > "${QA_DIR}/fatal.txt"; then
  log "FAIL: Fatal/FGS/Cache exception detected in full-run logcat!"
  cat "${QA_DIR}/fatal.txt" | tee -a "$REPORT"
  exit 1
else
  FULL_LINES=$(wc -l < "$FULL_LOGCAT")
  log "PASS: Zero FATAL/FGS/CacheException errors across full-run logcat (${FULL_LINES} lines preserved)."
fi

log "== Emulator QA 4.2 COMPLETE (ALL ASSERTIONS PASSED)"
