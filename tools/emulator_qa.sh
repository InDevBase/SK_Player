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
make_video corrupt.mp4 320 180 1 0 && : # kept as a real video; a corrupt fixture is pushed below

printf 'not a video' > "$TMP/broken.mp4"

push_fixture() { # local remote
  "$ADB" push "$TMP/$1" "$2" >/dev/null 2>&1 && echo "  pushed $2" || echo "  FAILED push $2"
}

echo "== installing fixtures on the device"
push_fixture movie1.mp4 /sdcard/Movies/fixture-movie1.mp4
push_fixture movie2.mp4 /sdcard/Movies/fixture-movie2.mp4
push_fixture download1.mp4 /sdcard/Download/fixture-download1.mp4
push_fixture camera1.mp4 /sdcard/DCIM/Camera/fixture-camera1.mp4
push_fixture broken.mp4 /sdcard/Download/fixture-broken.mp4

echo "== asking MediaStore to index them"
for f in /sdcard/Movies/fixture-movie1.mp4 /sdcard/Movies/fixture-movie2.mp4 \
         /sdcard/Download/fixture-download1.mp4 /sdcard/DCIM/Camera/fixture-camera1.mp4; do
  "$ADB" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE \
    -d "file://$f" >/dev/null 2>&1 || true
done

echo "== running the instrumentation suite (also installs the APKs)"
set +e
./gradlew --no-daemon --stacktrace connectedDebugAndroidTest
TEST_EXIT=$?
set -e

echo "== media visible to MediaStore after the run"
"$ADB" shell content query --uri content://media/external/video/media \
  --projection _id:_display_name 2>&1 | head -12 || true

echo "== pulling evidence while the device is still alive"
# `adb pull` from the app's external files dir silently produced nothing (the artifact held only
# logs), so the screenshots are streamed out as a tar through `run-as`, which runs as the app
# user and can always read its own storage.
"$ADB" shell run-as com.skplayer.app.debug ls -la files 2>&1 | head -5 || true
"$ADB" exec-out run-as com.skplayer.app.debug \
  tar -cf - -C /sdcard/Android/data/com.skplayer.app.debug/files screenshots \
  > qa/shots.tar 2>/dev/null || true
if [ -s qa/shots.tar ]; then
  tar -xf qa/shots.tar -C "$OUT" 2>/dev/null || true
  find "$OUT" -name '*.png' | sort
else
  echo "  tar export produced nothing; falling back to per-file cat"
  for f in $("$ADB" shell run-as com.skplayer.app.debug \
             ls /sdcard/Android/data/com.skplayer.app.debug/files/screenshots 2>/dev/null | tr -d '\r'); do
    "$ADB" exec-out run-as com.skplayer.app.debug \
      cat "/sdcard/Android/data/com.skplayer.app.debug/files/screenshots/$f" > "$OUT/$f" || true
  done
fi
"$ADB" pull /sdcard/Android/data/com.skplayer.app.debug/files/screenshots "$OUT" || true
"$ADB" logcat -d > qa/logcat-4.1.txt || true
"$ADB" shell dumpsys media_session > qa/dumpsys-media-session.txt || true
find qa -type f | sort | head -80

echo "== instrumentation exit code: $TEST_EXIT"
exit "$TEST_EXIT"
