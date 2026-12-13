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
