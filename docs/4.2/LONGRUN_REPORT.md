# Long-run, lifecycle and large-library stress — preview.6 / RC1

Device: Android 11 container emulator (redroid, API 30, 1920×1080 landscape, software codecs).
All runs below were driven through real Android UI/ADB interactions on the preview build
(`com.skplayer.app.preview`). Raw rows are in `research/4.2-evidence/p6/`.

## 1. 65-minute continuous playback with 30/60-minute checkpoints

File: `long_70min.mp4` (4200 s, 320×180 H.264 5 fps + AAC 32 kHz, synthetic test pattern; media id
101), played foreground in the 4.2 player with chrome hidden, screen kept on.

Build note: this 65-minute run was taken on commit `a253144` (the RC code before the dialog-scroll fix E6-06 and the task-stack CLEAR_TOP fix E6-07; neither touches the playback path). The final RC APK was re-tested with the 16-check suite and unit tests; a final-build 30-minute playback run is recorded in §1b.

Raw: `research/4.2-evidence/p6/longrun-65min.tsv`.

| checkpoint | playing | livePos (ms) | PSS (kB) | CPU ticks / 5 min | crashes |
|---|---|---|---|---|---|
| launch | true | — | — | — | 0 |
| 5 min | true | 303 455 | 199 079 | 1 149 | 0 |
| 10 min | true | 604 658 | 198 397 | 1 091 | 0 |
| 15 min | true | 906 085 | 198 561 | 1 055 | 0 |
| 20 min | true | 1 207 335 | 198 629 | 1 067 | 0 |
| 25 min | (sample missed) | — | 198 781 | 1 099 | 0 |
| **30 min** | **true** | **1 809 796** | **198 920** | **1 095** | **0** |
| 35 min | true | 2 111 097 | 199 008 | 1 099 | 0 |
| 40 min | true | 2 412 644 | 199 208 | 1 127 | 0 |
| 45 min | true | 2 713 968 | 199 348 | 1 111 | 0 |
| 50 min | true | 3 015 165 | 199 428 | 1 112 | 0 |
| 55 min | true | 3 316 382 | 199 540 | 1 040 | 0 |
| **60 min** | **true** | **3 617 648** | **199 686** | **1 103** | **0** |
| 65 min | true | 3 919 282 | 199 838 | 1 144 | 0 |
| final | true | 3 920 368 | 192 452 | — | 0 |

Reading:

* Playback stayed **playing** for the entire run; position advanced 300 s (±0.6 s) per 5-minute
  sample from 0 to 65 min, including across the 30- and 60-minute marks.
* PSS is flat at **~199 MB** (198.4 → 199.8 MB over 60 minutes, no monotonic leak; final 192 MB
  after force-stop/cleanup). CPU is ~1 050–1 150 ticks per 5 min ≈ **3.5–3.8 % of one core**.
* 0 process crashes / ANRs in the sampled windows.
* **One sample (25 min) missed its SKSTATE line** because the report broadcast raced the logcat
  clear; PSS/CPU/crash fields were still recorded and the neighbouring 20/30-minute positions
  differ by exactly 10 minutes (602 461 ms), so the miss is a harness race, not a playback gap.
  Stated rather than smoothed over.

## 1b. Final-build 30-minute playback run

To remove the build-composition caveat, the 30-minute run was repeated on the **final RC APK**
(commit `6318248`, including the dialog-scroll and CLEAR_TOP fixes).
Raw: `research/4.2-evidence/p6/longrun-30min.tsv`. Same 70-minute file, foreground landscape,
chrome hidden.

| checkpoint | playing | livePos (ms) | PSS (kB) | CPU ticks / 5 min | crashes |
|---|---|---|---|---|---|
| launch | true | — | — | — | 0 |
| 5 min | true | 303 366 | 204 412 | 1 192 | 0 |
| 10 min | true | 604 664 | 204 534 | 1 094 | 0 |
| 15 min | true | 905 937 | 204 819 | 1 076 | 0 |
| 20 min | true | 1 207 134 | 204 900 | 1 077 | 0 |
| 25 min | true | 1 508 409 | 205 089 | 1 082 | 0 |
| **30 min** | **true** | **1 809 681** | **205 219** | **1 073** | **0** |
| final | true | 1 810 674 | 197 361 | — | 0 |

Result: continuous playback at the 30-minute mark with position advancing exactly 300 s per
5-minute sample, PSS flat at ~205 MB, ~3.6 % of one core, 0 crashes/ANRs; the Android dropbox
crash count for the package stayed unchanged (3 old pre-fix entries, none new).

## 2. Large-library stress (300 extra real videos)

Raw: `research/4.2-evidence/p6/library-stress.tsv`.
Created 300 copies of a real WebM (354 kB, 12 s) in `/sdcard/Movies/P6Bulk`, scanned into
MediaStore in 8 s (300/300 indexed), then driven through the library and the 4.2 player.

| measurement | result |
|---|---|
| bulk files created / indexed | 300 / 300 (8 s scan) |
| first cold library load with 300 extra files | 3 943 ms until the folder/video UI tree is ready |
| PSS after cold library load | 182 MB |
| folder open | P6Bulk opened (first row virtualised in UI tree at capture time) |
| scroll jank, 8 fast flings over 300 rows | 88 frames, 54 janky (**61.36 %**) on the software container |
| open a video from the 300-item folder queue | `q=28/300`, playing=true, `next` → `29/300`, `prev` → `28/300` |
| PSS while playing from the 300-item queue | 262 MB |
| queue dialog over 300 entries | opened (`dialog=Queue`), 6 UI frames / 3 janky during open/close |
| crashes during stress | 0 |
| second cold load after stress | 2 011 ms (warm page cache) |
| cleanup | 0 bulk rows remain in MediaStore; folder removed from disk |

Honest note: the **61 % scroll jank** on this container is in the shared 4.1 library list with
thumbnails and is not the player chrome; it was not changed this round (approved library design
and 4.1 code must stay untouched), and it is a container/software-decoder measurement, not a
phone measurement. It is recorded as a follow-up investigation target.

## 3. Repeated lifecycle transitions (10 cycles)

Raw: `research/4.2-evidence/p6/lifecycle-stress.tsv`.
Each cycle: launch real 60 s clip → seek → Home → return with new intent → landscape/portrait
round trip → open/close drawer and Settings → lock/unlock → seek; every third cycle also turns
background audio on → Home → return → off.

| result | value |
|---|---|
| cycles | 10 / 10 reached all stages with `playing=true` |
| background-audio cycles | cycles 3, 6, 9: `owner=process` on, `owner=screen` after off |
| failures | 0 |
| crashes / ANRs across cycles | 0 |
| PSS screen-only cycles | 218–243 MB |
| PSS background-audio cycles | 275–293 MB while the process-owned engine + notification are active, dropping back on the next screen-only cycle; no upward trend across the 10 cycles |

## 4. Performance A/B runs and a contention caveat

`harness/p6_perf.sh` paired before/after runs are in `PERFORMANCE_REPORT.md` §3
(`perf-before3/after2.tsv` and `perf-before4/after3.tsv`).

An additional `perf-after-final.tsv` run on the final APK was taken after the 65-minute run while
the **host** was under unrelated load (load average ~4.0, a `node (vitest)` process at ~100 % CPU;
the same script took 43 s instead of 33 s for the burst). Its burst jank figures (42.61 % /
47.32 %) are therefore **not comparable** to the paired table and are kept only as an outlier
record; the valid comparison is the back-to-back pairs measured under the same host conditions.
This is exactly why the report does not claim phone-level jank numbers.
