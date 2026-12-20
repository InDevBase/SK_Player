# Performance report — interaction-time jank and resource use

Build under test: the integrated 4.2 player in `app/` (`com.skplayer.app.preview`).
Device: Android 11 container emulator (redroid), **software** video decoder
(`OMX.google.h264.decoder`), 1920 × 1080 logical landscape, 420 dpi.
**These are container numbers, not phone numbers.** No physical device was available.

## 1. The earlier numbers (kept for history)

The preview.2/preview.3 rounds measured a 12 s scripted interaction burst on the prototype:

| metric | before fix (`a09e096`) | preview.3 | change |
|---|---|---|---|
| frames rendered | 112 | 110 | — |
| janky frames | 64 (**57.1 %**) | 32 (**29.1 %**) | −28 points |
| p50 frame | 77 ms | 48 ms | −29 ms |
| p90 frame | 150 ms | 117 ms | −33 ms |

That fix removed a duplicate `snapshotFlow { exo.currentPosition }` collector and stopped the
ticker from publishing the clock while the chrome was hidden. The preview.4 stability run measured
74/467 (**15.85 %**) over seeks + two rotations, and the preview.5 60 s stability run measured
**26.61 %** on the same container.

## 2. Preview.6 — the reported jank investigation

The field report quoted **36.11 % janky frames**. That exact figure could not be reproduced on the
available emulator — the software decoder in the container dominates frame cost, and individual
runs swing widely (the same workload measured 3.4 % to 10.7 % in back-to-back runs during this
session). What *was* reproducible is the class of problem: an interaction burst (chrome, drawer,
seek row, transport, lock/unlock) generates avoidable app-side UI work on top of the decoder.

Code-level causes found and fixed in this round:

| cause | fix |
|---|---|
| `refreshDecoder()` was polled (5 Hz before round 20, then 2 Hz while the chrome was up) even though the decoder only changes on READY / tracks-changed / media-item transition | fully event-driven now: no ticker decoder poll; refreshed on `STATE_READY`, `onTracksChanged`, `onMediaItemTransition`, and on opening a sheet that shows it |
| the 500 ms loop polling an `AtomicReference` for playback failures ran forever | replaced with a Compose state written by the engine callback (event-driven) |
| hidden-chrome ticker still woke at 5 Hz while playing | adaptive interval: 200 ms only when the chrome / seek HUD / hold-2× / A-B loop needs it, otherwise 1 Hz (resume checkpoint still every 2 s) |
| the `AndroidView.update` lambda wrote `subtitlePadFraction` snapshot state on every recomposition | writes only when the value really moved (> 0.0005) |
| `onSeekStart` read `exo.currentPosition` without the teardown guard used elsewhere | guarded |
| `Player4State.entries` was a plain `var` (not snapshot state) | now `mutableStateOf`, so queue/list changes recompose correctly |
| background audio + library: the 4.1 `NowPlayingBar` bound the legacy `PlaybackService` in the preview build, posting a second notification and restoring a paused queue | preview build no longer binds the legacy session; explicit opens always start playback (`openQueue(..., startPlaying = true)`) |

Compose recomposition was also checked for duplicated collectors: there is one `ticker` coroutine,
one player listener (removed in `detach`), no `snapshotFlow`. The gesture layer keys its
`pointerInput` on `state.locked` only, so a gesture is not restarted mid-stream.

## 3. Paired before/after measurement

Method: the same APK workload (`harness/p6_perf.sh`) on the same emulator, back to back on the
preview.5 APK (`02df8b5`) and the preview.6 build (the only difference is this round's code).
Each workload is driven by real `adb` touch events on the real 1920 × 1080 player; `dumpsys
gfxinfo` is reset immediately before each measurement. The "after" APK was built from preview.6
before the final two commits (the dialog-scroll fix E6-06 and the CLEAR_TOP task fix E6-07);
neither touches the burst workload (direct player launch, no dialogs, no MainActivity), and the
final RC build was re-verified by the 16-check suite and unit tests. Two independent pairs were
captured:

| workload | before run A | after run A | before run B | after run B | median before → after |
|---|---|---|---|---|---|
| **interaction burst** (playing, real 60 s H.264, chrome/drawer/seek/pause/lock × 3) | 12/210 janky (5.71 %), p50 50, p90 90 | 5/217 (2.30 %), p50 50, p90 90 | 19/208 (9.13 %), p50 50, p90 90 | 7/213 (3.29 %), p50 50, p90 90 | **5.71 % → 2.30 %** (janky frames 12–19 → 5–7) |
| paused UI burst (same burst, paused, isolates Compose from decoding) | 5/187 (2.67 %) | 6/191 (3.14 %) | 11/184 (5.98 %) | 2/186 (1.08 %) | 4.33 % → 2.11 % (noisy; one pair flat) |
| idle, chrome hidden, playing 10 s | 7 frames | 8 frames | 7 frames | 8 frames | unchanged (~0.7–0.8 fps UI; video is on the SurfaceView) |
| background audio, 30 s on launcher, CPU | 6.53 % of one core | 6.33 % | 6.30 % | 6.37 % | **no measurable change** — software video decode dominates |
| background audio, paused 20 s, CPU | 0.3 % | 0.3 % | 0.4 % | 0.3 % | ~0.3 % (6–8 ticks / 20 s; at the measurement floor) |
| PSS after background run | 201 608 kB | 201 304 kB | 202 083 kB | 200 588 kB | ~201 MB, flat |

Earlier runs captured in `research/4.2-evidence/p6/perf-*.tsv`:
`perf-before.tsv` (first baseline, old harness), `perf-before2/after.tsv`,
`perf-before3/after2.tsv`, `perf-before4/after3.tsv`.

### Honest reading of these numbers

* **Improvement is real but modest and specific**: interaction-burst janky frames fell by
  roughly 60 % in both paired runs; p50/p90 did not move because the software decoder in the
  container sets the floor. The frozen-chrome idle frame count is unchanged, as expected.
* **The 36.11 % figure was not reproduced exactly**; the paired baseline on this emulator was
  5.7–9.1 % for the same kind of burst (and the container is noisy run to run). The root causes
  are application-side work that was removed, not number tuning.
* **Background CPU did not improve** in the 30 s playing sample: video decoding dominates. The
  hidden-chrome 5 Hz → 1 Hz ticker change is below the 10 ms tick resolution when paused
  (0.3 % both).
* **One later run was taken under unrelated host load** (load average ~4.0, a host `node (vitest)`
  at ~100 % CPU; the same script took 43 s instead of 33 s). It measured 98/230 janky frames
  (42.61 %) and is recorded in `perf-after-final.tsv` and disclosed in `LONGRUN_REPORT.md` §4. It
  is **excluded** from the paired comparison because the host conditions were not comparable,
  and it is the reason no single container number is presented as a phone measurement.
* **Do not generalise to a phone.** A vendor hardware decoder removes the container's decode cost;
  a physical-device run is still required to measure real 60/90/120 Hz pacing, thermal behaviour
  and battery (BLOCKED, no hardware).

## 4. Long-duration and stress runs

See `docs/4.2/LONGRUN_REPORT.md` and `research/4.2-evidence/p6/longrun-*.tsv`,
`library-stress.tsv`, `lifecycle-stress.tsv` for the 30/60-minute playback checkpoints, the
large-library load/scroll test and repeated lifecycle transitions. Those runs are separate from
this A/B table and are labelled with what they actually ran on.

## 5. How to reproduce

```bash
# the A/B benchmark (prints research/4.2-evidence/p6/perf-<label>.tsv)
bash harness/p6_perf.sh <label>

# the feature-correction suite (11 real-UI checks)
bash harness/p6_suite.sh
```

## 6. Verdict

| question | answer |
|---|---|
| Is there an application-side performance problem? | Yes — redundant polling / snapshot writes in the player; fixed and measured with a ~60 % reduction in janky frames in paired interaction bursts |
| Is the residual jank the app's fault? | Not established — it tracks the container's software H.264 decoder; a hardware device run is required before further optimisation |
| Did the fixes regress behaviour? | No — 366 JVM tests pass, p4 hit 14/14, landscape 7/8 (adb double-tap limit), real-media suite 16/16, preview.6 suite 16/16 on the final RC build |
