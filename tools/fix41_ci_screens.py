import io

p = '.github/workflows/android-verify.yml'
s = io.open(p, encoding='utf-8').read()

anchor = '''      - name: Run instrumentation tests on an emulator'''
assert anchor in s

seed = '''      - name: Seed lawful media fixtures and grant the media permission
        run: |
          # Reproducible, self-generated fixtures: no real user media, no downloaded content.
          sudo apt-get update -qq && sudo apt-get install -y -qq ffmpeg
          for i in 1 2; do
            ffmpeg -y -loglevel error -f lavfi -i testsrc=size=640x360:rate=25:duration=3 \\
              -f lavfi -i sine=frequency=$((300+i*100)):duration=3 \\
              -c:v libx264 -pix_fmt yuv420p -c:a aac -shortest /tmp/movie$i.mp4
            adb push /tmp/movie$i.mp4 /sdcard/Movies/fixture-movie$i.mp4
          done
          ffmpeg -y -loglevel error -f lavfi -i testsrc=size=480x270:rate=25:duration=2 \\
            -c:v libx264 -pix_fmt yuv420p /tmp/download1.mp4
          adb push /tmp/download1.mp4 /sdcard/Download/fixture-download1.mp4
          for f in /sdcard/Movies/fixture-movie1.mp4 /sdcard/Movies/fixture-movie2.mp4 \\
                   /sdcard/Download/fixture-download1.mp4; do
            adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file://$f" >/dev/null || true
          done
          adb shell pm grant com.skplayer.app.debug android.permission.READ_MEDIA_VIDEO || true
          adb shell pm grant com.skplayer.app.debug android.permission.POST_NOTIFICATIONS || true
          adb shell content query --uri content://media/external/video/media --projection _id:_display_name | head -5

'''

s = s.replace(anchor, seed + anchor, 1)

# capture the screenshots the instrumentation test writes
old_tail = '''      - name: Upload instrumentation reports'''
assert old_tail in s
capture = '''      - name: Pull the real runtime screenshots from the device
        if: always()
        run: |
          mkdir -p qa/screenshots-4.1
          adb shell run-as com.skplayer.app.debug ls files 2>/dev/null || true
          adb pull /sdcard/Android/data/com.skplayer.app.debug/files/screenshots \\
            qa/screenshots-4.1 || true
          adb logcat -d > qa/logcat-4.1.txt 2>/dev/null || true
          ls -la qa/screenshots-4.1 || true

      - name: Upload the screenshot evidence
        if: always()
        uses: actions/upload-artifact@v4
        with:
          name: screenshots-4.1
          path: qa/
          if-no-files-found: warn

''' + old_tail
s = s.replace(old_tail, capture, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print("CI: fixtures, permission grants, screenshot pull and artifact upload wired")
