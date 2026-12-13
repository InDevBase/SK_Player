# Landscape playback — MX Player 3.7.1 vs SK Player 4.2

Owner review round: home / media library **approved**, portrait playback **secondary**,
fullscreen landscape playback **primary**. This round compares only the landscape player.

- Web report: `prototype/4.2/serve/landscape.html`
- PDF: `docs/4.2/MX_VS_SK_LANDSCAPE_4.2.pdf` (13 pages, one per state, 1:1 with the captures)
- Generator: `prototype/4.2/make_landscape.py` (regenerates both from the evidence)
- Evidence: `research/4.2-evidence/land/mx` (MX, 15 files) and `.../land/sk` (SK, 15 files),
  each with a screenshot, the hierarchy dump and a meta file; manifests
  `land/manifest-mx.tsv` and `land/manifest-sk.tsv`
- Harnesses: `research/4.2-evidence/harness/session_land_mx.sh` and `session_land_sk.sh`

## Method

| | |
|---|---|
| device | Android 11 arm64 container (redroid), 1080 × 1920 physical, `wm size 1920x1080`, rotation 0, 420 dpi |
| captured frame | 1920 × 1080 px for **both** players, every state |
| same video | `demo_multitrack.mkv` — 30 s, 2 audio tracks (eng / tam), embedded SRT. Pushed to `/sdcard/Movies/SKFixtures/` for MX Player; the identical file is the prototype's asset for `open:1` |
| matching states | each pair is driven to the same playback condition before the capture, at the same seek position |
| MX Player | 3.7.1, `com.mxtech.videoplayer.ad`, versionCode 2001003591 |
| SK Player | prototype APK `artifacts/4.2/sk-player-4.2-playback-demo-debug.apk`, commit `e9ff073`, SHA-256 `89db8cb4…4807d` |
| order in the report | **MX Player at the top, SK Player below**, both full width — no side-by-side shrinking |

## The thirteen states

| # | state | MX evidence | SK evidence | result |
|---|---|---|---|---|
| 1 | controls visible | `mx/L01-chrome` | `sk/L01-chrome` | toolbar and play centre identical |
| 2 | controls hidden | `mx/L02-hidden` | `sk/L02-hidden` | both leave the bare frame |
| 3 | paused | `mx/L03-paused` | `sk/L03-paused` | chrome stays up in both |
| 4 | seekbar + transport | `mx/L04-seekbar-drag` | `sk/L04-transport` | **different right cluster** |
| 5 | brightness gesture | `mx/L05-brightness` | `sk/L05-brightness` | MX not observed (see limitations) |
| 6 | volume gesture | `mx/L06-volume` | `sk/L06-volume` | MX not observed (see limitations) |
| 7 | horizontal seeking | `arch/B07-landscape-seek-hud` | `sk/L07-seek-preview` | 60 s per width in both |
| 8 | screen lock | `mx/L08-locked` | `sk/L08-locked` | **chip in a different place** |
| 9 | subtitle positioning | `mx/L09-subtitle` (+ `L09b`) | `sk/L09-subtitle` (+ `L09b`) | MX anchors on the chrome top |
| 10 | audio track selection | `mx/L10-audio-track` | `sk/L10-audio-track` | same tracks; MX adds a SW row |
| 11 | aspect ratio selection | `mx/L11-aspect` | `sk/L11-aspect` | same twelve rows |
| 12 | overflow menu | `mx/L12-overflow` | `sk/L12-overflow` | **different vertical anchor** |
| 13 | zoom and pan | `mx/L13-zoom` | `sk/L13b-zoom-pan` | MX pinch unverified |

## Measured layout differences (1920 × 1080, px)

| # | element | MX Player 3.7.1 | SK Player 4.2 | delta |
|---|---|---|---|---|
| D-1 | toolbar band | 0,63–1920,189 (48 dp) | 0,63–1920,189 | none |
| D-2 | toolbar actions | playlist 1311–1437 · decoder 1437–1563 · caption 1563–1689 · audio 1689–1815 · overflow 1815–1920 | playlist 1311–1437 · decoder 1437–1563 (HW badge 1476–1525) · subtitle 1563–1689 · audio 1689–1805 · more 1805–1920 | audio slot ends 10 px earlier; decoder drawn as a badge |
| D-3 | seek row | pos 21–141 · bar 141–1779 · dur 1779–1899 | pos 0–104 · bar 120–1800 · dur 1816–1920 | bar 42 px wider, timestamps at the very edge |
| D-4 | transport, left | lock 24–173 · prev 556–825 · play 825–1094 · next 1094–1363 | identical | 0 px |
| D-5 | transport, right | **empty** (no ±10 s in landscape) | rewind 1597–1746 · forward 1746–1895 | **two extra buttons in SK** |
| D-6 | play centre | 959.5 | 959.5 | 0 px |
| D-7 | locked chip | 24,833–173,954 (transport slot, bottom-left) | 63,477–189,603 (48 dp, left centre) | **356 px higher in SK** |
| D-8 | drawer panel | 1395–1910 (196 dp), first row y 63, pitch 126 px | 1384–1899 (196 dp), first row y 21, pitch 126 px | 42 px higher, 11 px further left |
| D-9 | subtitle, chrome up | SubView 0,569–1920,723 | derived from the chrome height, box not exposed | MX value measured, SK value not measurable |
| D-10 | subtitle, chrome hidden | 0,926–1920,1080 | bottom edge, same band maths | not measurable for SK |
| D-11 | brightness HUD slot | 1747–1872 × 301–779 (right edge) | own HUD at the right edge | slot measured; MX visible state not producible |
| D-12 | volume HUD slot | 48–173 × 301–779 (left edge) | own HUD at the left edge | same limitation |

## Limitations (read before judging the report)

1. **MX brightness / volume HUD not observed.** A left-third vertical drag left
   `settings get system screen_brightness` at 102 (before = during = after) and both HUD nodes
   stayed `INVISIBLE`; the same gesture in the right third produced no volume change either.
   Only the *slot geometry* (D-11, D-12) is measured, from the hierarchy. No screenshot of the
   MX HUD is claimed. The earlier portrait set (`arch/A21`, `arch/A22`) carries the same caveat.
2. **MX pinch zoom cannot be injected** through adb. The zoom entry point is captured
   (`L13-zoom`); the zoomed surface is not.
3. **SK subtitle box** is drawn inside Media3's subtitle view and is not exposed through the
   accessibility tree, so its exact pixels are not compared.
4. Landscape is a logical display (`wm size`), not a physical rotation: no sensor, no HDR, no
   PiP. The container was restarted for this round (it had been killed by the OOM reaper) and
   had to be recreated so that binderfs came back.
5. Screenshots are composited frames; MX draws its seek and gesture HUDs on a canvas that
   leaves no view nodes, which is why those states are labelled "not comparable" rather than
   guessed.

## Reproduce

```bash
adb -s localhost:5555 shell wm size 1920x1080          # landscape
bash research/4.2-evidence/harness/session_land_mx.sh  # 15 MX states
bash research/4.2-evidence/harness/session_land_sk.sh  # 15 SK states
python3 prototype/4.2/make_landscape.py                # page + PDF
```
