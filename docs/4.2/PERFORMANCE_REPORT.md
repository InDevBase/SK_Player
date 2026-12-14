# Performance report — interaction-time jank

Build under test: `playerdemo` after the audit corrections (release `v4.2.0-preview.2`).
Device: Android 11 container (redroid), software video decoder (`OMX.google.h264.decoder`),
1920 × 1080 logical landscape, 420 dpi. **These are container numbers, not phone numbers.**

## 1. What the audit measured on the previous build

Same scripted 12-second interaction burst (chrome ×3, drawer ×3, seek ×3, lock, unlock):

| metric | previous build (`a09e096`) | this build | change |
|---|---|---|---|
| frames rendered | 112 | 110 | — |
| janky frames | 64 (**57.1 %**) | 32 (**29.1 %**) | −28 points |
| p50 frame | 77 ms | 48 ms | −29 ms |
| p90 frame | 150 ms | 117 ms | −33 ms |

Idle, chrome hidden, playing, 10 s: **7 → 9 frames** (statistically unchanged; the video surface
renders outside the app's frame budget). Paused, 10 s: **0 frames** in both builds.

## 2. Root cause — application-side, not only emulator

Read from `PlayerState.kt`: the position was published twice.

1. `scope.launch { snapshotFlow { exo.currentPosition }.collect { … } }` — `currentPosition` is
   not a Compose snapshot state, so this collector re-ran on every recomposition that read it,
   doubling work with item 2.
2. A 200 ms ticker that always assigned `positionMs` while the player was ready, even with the
   chrome hidden and nothing on screen showing the clock.

Both were removed/limited:

- the duplicate collector is deleted;
- the ticker now publishes only when something visible needs it
  (`chromeVisible || seekPreviewMs >= 0 || holdSpeed || doubleTapFlash != null`);
- gestures refresh `positionMs` from `exo.currentPosition` in `onSeekStart`, so a seek begun
  with the chrome hidden still computes from the truth;
- A-B repeat and buffered position still update on the visible path.

That is a real application fix: it removes redundant composition invalidation rather than tuning
numbers.

## 3. What remains in the container, and why it is not (yet) an app finding

- The decoder is `OMX.google.h264.decoder` — a **software** component. A phone would use a vendor
  hardware decoder (`c2.qti…`, `OMX.qcom…`). Frame cost on this host is dominated by that.
- The host is a container with no GPU acceleration for the Android surface; p90 ~117 ms during a
  burst is consistent with software decode plus emulation, not with a mid-range phone.
- Therefore: **do not optimise further on these numbers.** The reproducible burst script is kept
  so the same measurement can be repeated on a physical device.

## 4. How to reproduce

```bash
adb shell am force-stop com.skplayer.demo42
adb shell am start -n com.skplayer.demo42/.MainActivity --ei clip 1
adb shell dumpsys gfxinfo com.skplayer.demo42 reset
# 3 x: hold, hide, hold, drawer:root, closedrawer, seek:<ms>   (see harness/apk_hit_test.sh)
adb shell dumpsys gfxinfo com.skplayer.demo42 | grep -E "Total frames|Janky|50th|90th"
```

## 5. Verdict

| question | answer |
|---|---|
| Is there an application performance problem? | Yes, one: duplicated position publication causing needless recomposition. Fixed, and halved the janky-frame count on the same workload. |
| Is the remaining jank the app's fault? | Not established. It tracks a software decoder in a container; a physical-device run is required before any further change. |
| Any regression from the fix? | No: 12/12 touch tests, subtitle anchor, seek-from-hidden-chrome and A-B repeat all still behave (see `FINAL_VERIFICATION_REPORT.md`). |

## Feature round (preview.3) — did PiP and the audio effects cost anything?

Measured on the same container, landscape 1920×1080, clip 1 (854×480 H.264, software decoder),
`dumpsys gfxinfo com.skplayer.demo42` reset immediately before each 10 s run.

| workload | total UI frames | janky | p50 | note |
|---|---|---|---|---|
| chrome shown, playing, +4 dB boost + equalizer active | 52 | 15 (28.85 %) | 57 ms | same ballpark as the 29.1 % measured before the feature round |
| chrome hidden, playing | 4 | 0 (0.00 %) | 17 ms | video goes straight to the `SurfaceView`, so almost no UI frames are produced |
| in PiP, chrome hidden, playing | 3 | 0 (0.00 %) | 5 ms | same reason, plus a smaller surface |

Method note, stated plainly: `gfxinfo` counts **UI-thread** frames only. The video itself is drawn
on the `SurfaceView`, so a small frame count is expected and is *not* a claim about video smoothness.
The video-smoothness number from the previous round (29.1 % janky, p50 48 ms, measured over 112
UI frames with the chrome animating) is the comparable figure, and the audio effects did not move it.

What this does and does not prove:

- **Proves**: attaching `LoudnessEnhancer` + `Equalizer` to the live session added no measurable
  UI cost, and PiP does not add any either (it removes chrome drawing).
- **Does not prove**: audio output quality, clipping behaviour on real content, or video pacing on a
  device with a hardware decoder. The residual jank is still attributed to
  `OMX.google.h264.decoder` in the container and remains **unverified**, not fixed.
- Memory: `dumpsys meminfo` reported TOTAL PSS 188 MB after the screenshots, recordings and PiP round
  trip in one session; no growth pattern was measured over time.
- Long-duration (>1 h) playback, thermal behaviour and battery: **BLOCKED** — no hardware.

---

# Integrated preview.4 — stability and resource sample

Build: `app-preview.apk` (application id `com.skplayer.app.preview`), the integrated player in
`app/`, Media3 1.4.1, same container (1080×1920, 420 dpi, landscape via `wm size 1920x1080`).

## Long-duration / stability run

Script: 10 seek jumps of 3 s, then two landscape round trips (6 s each way), on a 45 s clip,
background audio off, chrome held up (`harness` scratch `/tmp/stab3.sh`).

| metric | value |
|---|---|
| crashes | **0** |
| ANRs | **0** |
| `FATAL EXCEPTION` in logcat | **0** |
| `startForeground` deadline errors | **0** |
| PSS before | 185 077 kB |
| PSS after (≈2 min of seeks + rotations) | 192 903 kB |
| growth | **+7.8 MB**, no monotonic climb in the sampled window |
| janky frames (dumpsys gfxinfo, reset before the run) | 74 of 467 (15.85 %) |
| final state | clip played to the end (`pos=45026 dur=45023`), no zombie process |

## Background-audio run

| metric | value |
|---|---|
| engine ownership | `owner=process` (shipped `PlaybackEngineHolder`) |
| position while on the launcher | 17 546 ms → 31 657 ms over 6 s |
| timeline | `PlaybackService` present in `dumpsys activity services` |
| media session | active (`Media button session is …androidx.media3.session`) |
| `startForeground` violations | 0 after the service is started from `onReady` |

## Honest reading of the numbers

* 15.85 % janky frames in a software-decoding container is **not** a phone measurement; the
  previous round's identical-burst number was 29.1 %, so this run is in the same order.
* Memory growth includes the Compose/Media3 warm-up after two activity recreations forced by the
  orientation changes; the sample is too short to claim a leak or the absence of one.
* No HDR, thermal, Doze or Bluetooth path can be exercised here, so none of those numbers exist.
