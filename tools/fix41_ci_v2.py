import io

p = '.github/workflows/android-verify.yml'
s = io.open(p, encoding='utf-8').read()

# ---- 1. hard job budget so a hung emulator can never block the queue for hours ----
if 'timeout-minutes' not in s.split('instrumentation:')[1][:400]:
    s = s.replace('''    needs: unit-and-lint''', '''    needs: unit-and-lint
    # A hung emulator must fail the job, not occupy it for hours (the first attempt sat in
    # progress indefinitely with no budget).
    timeout-minutes: 70''', 1)

# ---- 2. fixtures + grants + tests + screenshot pull all happen while the emulator is up ----
start = s.index('      - name: Seed lawful media fixtures and grant the media permission')
end = s.index('      - name: Upload the screenshot evidence')
script_block = '''      - name: Emulator QA: fixtures, runtime tests and screenshot capture
        uses: reactivecircus/android-emulator-runner@v2
        with:
          api-level: 34
          arch: x86_64
          target: google_apis
          disable-animations: true
          # Everything that needs the running device happens here. Copying screenshots in a
          # later step cannot work: the emulator is already gone by then.
          script: |
            set -x
            ADB="$ANDROID_HOME/platform-tools/adb"
            "$ADB" wait-for-device
            "$ADB" shell input keyevent 82 || true

            mkdir -p qa/screenshots-4.1

            # Reproducible, self-generated fixtures - lawful content only.
            for i in 1 2; do
              ffmpeg -y -loglevel error -f lavfi -i testsrc=size=640x360:rate=25:duration=3 \\
                -f lavfi -i sine=frequency=$((300+i*100)):duration=3 \\
                -c:v libx264 -pix_fmt yuv420p -c:a aac -shortest /tmp/movie$i.mp4 || true
              "$ADB" push /tmp/movie$i.mp4 /sdcard/Movies/fixture-movie$i.mp4 || true
            done
            ffmpeg -y -loglevel error -f lavfi -i testsrc=size=480x270:rate=25:duration=2 \\
              -c:v libx264 -pix_fmt yuv420p /tmp/download1.mp4 || true
            "$ADB" push /tmp/download1.mp4 /sdcard/Download/fixture-download1.mp4 || true
            ffmpeg -y -loglevel error -f lavfi -i testsrc=size=480x270:rate=25:duration=2 \\
              -c:v libx264 -pix_fmt yuv420p /tmp/camera1.mp4 || true
            "$ADB" push /tmp/camera1.mp4 /sdcard/DCIM/Camera/fixture-camera1.mp4 || true

            for f in /sdcard/Movies/fixture-movie1.mp4 /sdcard/Movies/fixture-movie2.mp4 \\
                     /sdcard/Download/fixture-download1.mp4 /sdcard/DCIM/Camera/fixture-camera1.mp4; do
              "$ADB" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE \\
                -d "file://$f" >/dev/null 2>&1 || true
              "$ADB" shell cmd media_session scan 2>/dev/null || true
            done
            "$ADB" shell content call --uri content://media --method scan_volume \\
              --arg external_primary >/dev/null 2>&1 || true

            "$ADB" shell pm grant com.skplayer.app.debug android.permission.READ_MEDIA_VIDEO || true
            "$ADB" shell pm grant com.skplayer.app.debug android.permission.POST_NOTIFICATIONS || true
            "$ADB" shell content query --uri content://media/external/video/media \\
              --projection _id:_display_name 2>&1 | head -10

            set +e
            ./gradlew --no-daemon --stacktrace connectedDebugAndroidTest
            TEST_EXIT=$?
            set -e

            # Fetch the evidence while the device still exists.
            "$ADB" pull /sdcard/Android/data/com.skplayer.app.debug/files/screenshots \\
              qa/screenshots-4.1 || true
            "$ADB" logcat -d > qa/logcat-4.1.txt || true
            find qa -type f | head -60

            exit $TEST_EXIT

'''
s = s[:start] + script_block + s[end:]
io.open(p, 'w', encoding='utf-8').write(s)
import yaml
yaml.safe_load(open(p))
print("emulator script now owns fixtures, tests and screenshot pull; job budget 70 min")
