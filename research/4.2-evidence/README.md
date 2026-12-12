# research/4.2-evidence — how this set was produced

Authorized black-box observation of the owner-supplied **MX Player 3.7.1** build
(`com.mxtech.videoplayer.ad`, versionCode 2001003591). No APK was decompiled, unpacked
or copied; only the running UI was observed.

## What is here

| path | content |
|---|---|
| `INDEX.md` | every capture, what it establishes, sha256/16, which artifacts exist |
| `MEASUREMENTS.md` | dp table generated from the captured hierarchies (`harness/measure.py`) |
| `screens/` | 99 PNGs at 1080×1920 |
| `trees/` | per-capture parse: `*.view.txt` (absolute bounds from `dumpsys`), `*.a11y.txt` (uiautomator), `*.viewall.txt` (incl. hidden) |
| `dumpsys/` | raw `dumpsys activity top -a` output (source of every bound) |
| `notes/` | per-capture `.meta` (time, focus, hashes) and `*.rows` (drawer/sheet inventories) |
| `harness/` | the tools below |

## Device

Android 11 arm64 container (`redroid`, binderfs + memfd), 1080×1920 px, 420 dpi
(2.625 px/dp), 411 dp wide, immersive (app hides both system bars).
Fixture: `long_feature.mkv` — 20:00, 1280×720, two AAC tracks (eng/tam), embedded SRT,
plus seven short clips in `/sdcard/Movies/SKFixtures`.

## Reproducing the device

The observation device was a privileged `redroid` container. It is **stopped** now;
to bring it back:

```bash
sudo modprobe binder_linux devices="binder,hwbinder,vndbinder"
sudo mkdir -p /dev/binderfs && sudo mount -t binder binder /dev/binderfs
sudo docker run -itd --privileged --name redroid -v /home/ubuntu/redroid-data:/data \
  -p 5555:5555 redroid/redroid:11.0.0-latest \
  androidboot.redroid_width=1080 androidboot.redroid_height=1920 \
  androidboot.redroid_dpi=420 androidboot.use_memfd=true
adb connect localhost:5555 && adb install -r "<owner-supplied>.apk"
```

The container is privileged and must not be exposed beyond localhost.

## Harness

```bash
export ADB="adb -s <serial>"          # defaults to localhost:5555
./harness/capture.sh  NAME "note"      # library/menu capture: XML + PNG + parse
./harness/player_capture.sh NAME "note" # player capture: PNG + full view hierarchy + a11y
./harness/session_a.sh                 # the 21-step player-menu pass  -> manifest-session-a.tsv
./harness/session_b.sh                 # gesture pass                  -> manifest-session-b.tsv
python3 harness/autohide.py 3          # auto-hide delay in ms
python3 harness/probe.py {colors|seek|accent|thumb|bbox|col} ...
python3 harness/viewparse.py dumpsys/X.txt [--all]
python3 harness/uiparse.py  trees/X.a11y.xml
python3 harness/tap_text.py /tmp/ui.xml "Label"      # tap by visible text, never by memory
python3 harness/measure.py             # rebuild MEASUREMENTS.md
python3 harness/make_index.py          # rebuild INDEX.md
```

Rules the harnesses enforce, learned the hard way in this session:

1. **Never tap a remembered coordinate.** MX's drawer grows a row
   (`Select subtitle`) when media has a subtitle track, which shifts every row by 48 dp.
   `tap_text.py` reads the current dump instead.
2. **`uiautomator` cannot see the player chrome.** Use `dumpsys activity top -a` and
   `viewparse.py`; that is the only source of the measured control rectangles.
3. **`dumpsys` frames are parent-relative.** `viewparse.py` accumulates offsets.
4. **A `dumpsys` snapshot can land after the chrome auto-hides (≈2 s).** Capture the
   screenshot first, or pause the video (chrome stays while paused).
5. **One `BACK` closes the drawer; two leave the player.** Reopen through the library
   (`open_via_library`) instead of guessing.
6. **Never overwrite a capture.** A repeated name gets `-2`, `-3`, so two states can
   never share a file.

## What this set does not contain

* Nothing from inside the APK: no resources, no DEX strings, no manifest components
  beyond the package metadata printed by `aapt2 dump badging`.
* No MX artwork, icon or font — only measurements of where things are and how dark the
  scrim is.
* No state that could not be reached: brightness/volume HUDs, pinch zoom and a true
  sensor rotation are absent here and are listed as open steps in
  `docs/4.2/MX_PLAYER_OBSERVATION_REPORT.md` §9.
