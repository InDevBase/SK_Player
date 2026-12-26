#!/usr/bin/env bash
# Emulator QA for SK Player 4.1: fixtures, runtime tests, screenshot extraction.
#
# This must be a single script file, not an inline `script:` block: the emulator action runs
# every line of that block in a separate `/bin/sh -c`, so variables, loops and `|| true`
# guards do not survive from one line to the next (that is why the first attempts failed with
# `: Permission denied` / exit 127).
set -u

ADB="${ANDROID_HOME:-/usr/local/lib/android/sdk}/platform-tools/adb"
OUT="qa/screenshots-4.1"
mkdir -p "$OUT"

if ! command -v ffmpeg >/dev/null 2>&1; then
  sudo apt-get update -qq && sudo apt-get install -y -qq ffmpeg
fi

echo "== waiting for device"
"$ADB" wait-for-device
"$ADB" shell input keyevent 82 || true

# ---------------------------------------------------------------------------
# Lawful, self-generated fixtures: regenerated on every run, no downloaded media.
# ---------------------------------------------------------------------------
TMP="$(mktemp -d)"
make_video() { # name width height seconds audio(0|1)
  local name="$1" w="$2" h="$3" secs="$4" audio="$5"
  if [ "$audio" = "1" ]; then
    ffmpeg -y -loglevel error -f lavfi -i "testsrc=size=${w}x${h}:rate=25:duration=${secs}" \
      -f lavfi -i "sine=frequency=440:duration=${secs}" \
      -c:v libx264 -pix_fmt yuv420p -c:a aac -shortest "$TMP/$name" || return 1
  else
    ffmpeg -y -loglevel error -f lavfi -i "testsrc=size=${w}x${h}:rate=25:duration=${secs}" \
      -c:v libx264 -pix_fmt yuv420p "$TMP/$name" || return 1
  fi
}

echo "== generating fixtures"
make_video movie1.mp4 640 360 3 1
make_video movie2.mp4 480 270 3 1
make_video download1.mp4 480 270 2 0
make_video camera1.mp4 640 360 2 0
# The player chapter needs a clip long enough that playback cannot finish while the test is
# opening menus, locking the screen and rotating. With the 2-3 s fixtures above, every menu step
# ran against an already-completed player, which is why player-quick-menu, player-settings and
# player-locked failed their guards. 180 s is plenty and testsrc compresses to a small file.
make_video long1.mp4 640 360 180 1
make_video corrupt.mp4 320 180 1 0 && : # kept as a real video; a corrupt fixture is pushed below

printf 'not a video' > "$TMP/broken.mp4"
# A real subtitle file next to the fixtures. The deck's Subtitles control opens the system picker
# when a video carries no text track, so without this file the picker is the only thing that can
# open - and the harness then has to treat "no subtitle track" as the honest result.
cat > "$TMP/fixture.srt" <<'SRT'
1
00:00:00,000 --> 00:00:20,000
SK Player QA subtitle line one

2
00:00:20,000 --> 00:01:00,000
SK Player QA subtitle line two
SRT

push_fixture() { # local remote
  "$ADB" push "$TMP/$1" "$2" >/dev/null 2>&1 && echo "  pushed $2" || echo "  FAILED push $2"
}

echo "== installing fixtures on the device"
push_fixture movie1.mp4 /sdcard/Movies/fixture-movie1.mp4
push_fixture movie2.mp4 /sdcard/Movies/fixture-movie2.mp4
push_fixture long1.mp4 /sdcard/Movies/fixture-long.mp4
push_fixture download1.mp4 /sdcard/Download/fixture-download1.mp4
push_fixture camera1.mp4 /sdcard/DCIM/Camera/fixture-camera1.mp4
push_fixture broken.mp4 /sdcard/Download/fixture-broken.mp4
push_fixture fixture.srt /sdcard/Download/fixture.srt
# Multi-track fixture (Phase 4): two real audio tracks and an embedded SubRip subtitle track, so
# the deck's Audio track and Subtitles controls open their own sheets instead of the system picker.
# Generated from ffmpeg's synthetic sources by tools/make_track_fixture.py - no downloaded media.
if python3 "$(dirname "$0")/make_track_fixture.py" "$TMP/fixture-tracks.mkv" >/dev/null 2>&1; then
  push_fixture fixture-tracks.mkv /sdcard/Movies/fixture-tracks.mkv
else
  echo "  FAILED to generate fixture-tracks.mkv"
fi

echo "== asking MediaStore to index them"
for f in /sdcard/Movies/fixture-movie1.mp4 /sdcard/Movies/fixture-movie2.mp4 \
         /sdcard/Movies/fixture-long.mp4 \
         /sdcard/Download/fixture-download1.mp4 /sdcard/DCIM/Camera/fixture-camera1.mp4 \
         /sdcard/Movies/fixture-tracks.mkv; do
  "$ADB" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE \
    -d "file://$f" >/dev/null 2>&1 || true
done

echo "== running the instrumentation suite (also installs the APKs)"
# Permissions before the run, so the app never starts on a permission screen.
"$ADB" shell pm grant com.skplayer.app.debug android.permission.READ_MEDIA_VIDEO 2>/dev/null || true
"$ADB" shell pm install-existing com.skplayer.app.debug >/dev/null 2>&1 || true

ANDROID_LOCK_BIN="${ANDROID_BUILD_LOCK_BIN:-$(command -v android-build-lock 2>/dev/null || true)}"
[ -n "$ANDROID_LOCK_BIN" ] || ANDROID_LOCK_BIN="$HOME/.local/bin/android-build-lock"
if [ ! -x "$ANDROID_LOCK_BIN" ]; then
  echo "android-build-lock not found; set ANDROID_BUILD_LOCK_BIN or add it to PATH" >&2
  exit 127
fi

set +e
"$ANDROID_LOCK_BIN" ./gradlew --no-daemon --stacktrace connectedDebugAndroidTest
TEST_EXIT=$?
set -e

echo "== media visible to MediaStore after the run"
"$ADB" shell content query --uri content://media/external/video/media \
  --projection _id:_display_name 2>&1 | head -12 || true

echo "== pulling evidence while the device is still alive"
# The screenshots are published to the public Pictures collection by the test, because Gradle
# uninstalls the app right after the run (run-as then reports "unknown package").
#
# Evidence-integrity fix (4.1): the local output directory is emptied first. Previously the pull
# failed (the device had no such directory) and the script then counted the *committed*
# screenshots from the repository as if they had just been captured, so a run that captured
# nothing still reported "png-count: 7" and its artefact looked like fresh evidence.
rm -rf "$OUT"
mkdir -p "$OUT"
if "$ADB" pull /sdcard/Pictures/SKPlayerQA/. "$OUT" 2>/dev/null; then
  echo "pulled from /sdcard/Pictures/SKPlayerQA"
else
  echo "NOTHING PULLED: the device has no /sdcard/Pictures/SKPlayerQA"
fi
# The test also leaves the per-step manifest and the missing list, published through MediaStore
# so they survive the uninstall Gradle performs after the run.
if "$ADB" pull /sdcard/Download/SKPlayerQA/. "$OUT" 2>/dev/null; then
  echo "pulled manifest/missing from /sdcard/Download/SKPlayerQA"
fi
find "$OUT" -name '*.png' | sort | head -60
echo "png-count: $(find "$OUT" -name '*.png' | wc -l)"
echo "-- manifest --"; cat "$OUT/manifest.txt" 2>/dev/null || echo "(none)"
echo "-- missing --"; cat "$OUT/missing.txt" 2>/dev/null || echo "(none)"
echo "-- end evidence --"
"$ADB" logcat -d > qa/logcat-4.1.txt || true
"$ADB" shell dumpsys media_session > qa/dumpsys-media-session.txt || true
find qa -type f | sort | head -80

echo "== instrumentation exit code: $TEST_EXIT"
exit "$TEST_EXIT"
