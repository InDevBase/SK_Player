# Phase 2 — resume-history mismatch and 61.36 % library scrolling jank investigation

Status: **investigated with reproducible evidence; no app code changed** (owner approval awaited
before implementing fixes or the new Home/Library design). RC1 APK was restored on the local
emulator after the measurement probes; temporary probe worktree was removed.

## 1. Resume history mismatch — confirmed

### Root cause

Two independent resume stores exist:

| writer | file | key/value |
|---|---|---|
| 4.2 player (`Player4State` → `Player4Prefs.savePosition`, `Player4Prefs.kt:93-102`) | `sk_player_p4.xml` | raw `pos:<uri>` / `dur:<uri>` |
| 4.1 player (`PlaybackHistory.save`, `PlaybackHistory.kt:73-80`) and the Library (`LibraryDerived.compute` / `VideoRow.resumePoint` / `ContinueWatchingCard`) | `sk_positions.xml` | keyed `h_<sha256(uri)>` + `ht_<sha256>` |

In the preview/4.2 build, Library taps open `Player4Activity` (4.2), so positions are only written
to `sk_player_p4.xml`. The Library reads only `PlaybackHistory`, so it never sees them.

### Reproduced on the local Android 11 emulator (RC1)

1. Removed `shared_prefs/sk_positions.xml`, launched Library, opened Movies, played
   `long_60s.mp4` (media/53) ~7 s, returned to Library.
2. Observed (`research/4.2-evidence/phase2/resume-mismatch/evidence.txt`):
   - `shared_prefs/` list: `sk_player_p4.xml`, `sk_player_queue.xml`, `sk_player_sync.xml`,
     `sk_session.xml`, `skplayer_library.xml` — **no `sk_positions.xml`**;
   - `sk_player_p4.xml` contains `pos:content://media/external/video/media/53 value="16552"`;
   - Home tree: no `Continue watching` node (`library/trees/15-home-continue-watching.xml`);
   - Movies tree: `long_60s.mp4` metadata `480p · 22.0 MB · 6 days ago` with no remaining-time
     overlay / no resume indicator.
3. Screenshots: `library/screens/15-home-continue-watching.png`,
   `16-folder-progress.png` (identical to a fresh list).
4. Consequences: no Continue-watching rail, no progress/“left” overlay, no Watched mark, and the
   video options menu never offers “Play from beginning” for 4.2-played videos (it is shown only
   when `resume != null`). Reopening the same item directly in the 4.2 player still resumes from
   `Player4Prefs`, so the data is not lost — only invisible/misaligned in Home/Library.

### Proposed fix (needs owner approval; not implemented)

- Make `Player4State` persist resume progress through `PlaybackHistory.save(context, clip.key,
  position)` (same 2 s throttle + release/ended checkpoints), and mark completion when the clip
  ends; keep `Player4Prefs` for settings/legacy migration or delegate its position methods to
  `PlaybackHistory` so there is one truth.
- Refresh Library derived state when returning from the player (it currently recomputes on
  `videos`/`refreshKey` only; a player-exit refresh tick would be needed if the store is unified).
- Add JVM + device checks: play in 4.2 → Library shows progress + Continue watching; options menu
  offers “Play from beginning”; completed item shows Watched.

## 2. 61.36 % library scrolling jank — measured and bounded

### Baseline reproduction / variance

Original Phase 1 run (`harness/p6_library_stress.sh`, 300 files, 8 flings): 88 UI frames,
54 janky (**61.36 %**), p50 50 ms, p90 90 ms.

Controlled repeats with `harness/phase2_library_perf.sh` on the same 300-file folder and the
**RC1 APK** (7 runs across two sessions, host load 0.9–1.6):
`perf-rc1-baseline.tsv` (10.47 %, 26.00 %, 33.96 %) + `perf-rc1-baseline-repeat.tsv`
(11.11 %, 33.33 %, 20.83 %, 8.70 %). Combined: **8.70–33.96 %, median 20.83 %**, median 50 UI
frames, p50 50 ms / p90 90 ms, CPU ticks 365–564, peak PSS 237–243 MB.
The exact 61.36 % figure is **not a stable app-only number** on this container; it was measured
under different container/host conditions. Large-library scrolling still shows real per-frame
cost; the probes below isolate where it comes from.

### Probe experiments (temporary worktree from RC1, not committed; same 300 files)

| variant | what changed in probe | janky % (3–4 runs) | median janky | median CPU ticks / 8 flings | median peak PSS |
|---|---|---|---|---|---|
| RC1 baseline (7 runs) | none | 8.70–33.96 % | **20.83 %** | **393** | **238 MB** |
| P1 resume lookup off | `VideoRow`/`ContinueWatchingCard` `PlaybackHistory.resumePoint` replaced by null | 28.85, 4.35, 19.61 | 19.61 % | 396 | 241 MB |
| P2 thumbnails off | `VideoThumbnail` does not call `loadThumbnail` | 4.55, 36.59, 25.58 | 25.58 % | **309 (−21 %)** | **199 MB (−39 MB)** |
| P3 thumbnails paused while flinging | `VideoThumbnail` `enabled = !state.isScrollInProgress` passed through `VideoList`/`FolderList` | 49.09, 10.91, 12.73 | 12.73 % | 452 | 243 MB |

Files: `research/4.2-evidence/phase2/jank/perf-*.tsv`.

Interpretation (honest limits):
- **Thumbnail decoding is a real cost**: removing it cuts CPU by ~21 % and PSS by ~39 MB on the
  same workload. It is the strongest measured contributor to resource use.
- **Per-row resume lookup is not the main jank cause** in these runs (median CPU 396 vs 393;
  PSS unchanged), though it is still synchronous SHA-256/SharedPreferences work on the
  composition thread and should be batched for correctness on large libraries.
- **Pausing thumbnail loads during fling** showed a lower median janky % (12.73 vs 20.83) in 2 of
  3 runs, but CPU was not lower in that probe (the `state.isScrollInProgress` read recomposes the
  visible list and the retained frames window included post-fling loads). It is a promising
  direction, not a proven fix.
- Janky-percentage variance is high in this software-rendered container (p50 50 ms / p90 90 ms in
  every variant), so percentages alone must not be used to accept a fix. No physical hardware
  measurement exists (BLOCKED).

### Source-level contributors observed (no code changed)

1. `VideoRow` and `ContinueWatchingCard` call `PlaybackHistory.resumePoint(context, uri)` once per
   composed row; each call hashes the URI twice (SHA-256) and reads SharedPreferences on the
   main thread. `LibraryDerived` already builds a `ResumeLookup` snapshot off-thread, but does not
   expose per-video resume points to rows.
2. `VideoThumbnail` launches an unbounded `LaunchedEffect` per composed row calling
   `ContentResolver.loadThumbnail(uri, 384×216)`; during fast flings dozens of decodes start at
   once (LruCache is 24 MB, ~70 thumbnails), while folder previews display at only 50 dp yet
   request the same 384×216 size.
3. Each `VideoRow`/`FolderRow` allocates gradient `Brush` objects in composition; `VideoList`/
   `FolderList` put `HorizontalDivider` as separate lazy items (2 items per row), and
   `LazyColumn` has no `contentType`.
4. `LibraryDerived.compute` recomputes only on `videos`/`refreshKey`; after the resume store is
   unified it will need a refresh trigger on returning from the 4.2 player.

### Recommended fix plan (awaiting owner approval)

- Batch resume lookups: include per-video `ResumePoint` in `LibraryDerived` and pass it into rows
  (removes per-row SHA-256 + SharedPreferences from composition).
- Throttle/limit thumbnail decodes: reduce requested size by display size (e.g., 50 dp previews vs
  132 dp rows), cap concurrent decodes (semaphore 2–4), and defer decoding while
  `LazyListState.isScrollInProgress` without recomposing every row (e.g., shared gate/state read
  only by the loader or `snapshotFlow` gate), then load visible rows when idle.
- Micro-optimisations: hoist constant gradient brushes, flatten row+divider into one lazy item,
  add `contentType`.
- Measure with more repetitions on the same host and on a hardware device; keep the RC1 APK
  available for paired comparisons. Do not claim a fix until frames/jank and CPU/PSS improve
  together and the visual design is unchanged.

## 3. Additional finding from Android 16 testing — decoder read-back becomes `none`

- On Emuly Android 16 the first real-library open reported
  `decoder=c2.goldfish.h264.decoder kind=hardware`, but after `REPEAT_MODE_ONE`/loop transitions
  (and after the rename/delete sequence) later SKSTATE reports showed `decoder=none kind=unknown`
  while playback continued.
- Source: `Media3Backend.noteMediaId()` sets `decoderStatus = DecoderStatusClassifier.unknown()`
  on every media-item transition; `onMediaItemTransition` in `Player4State` calls `noteMediaId`
  unconditionally. On a repeat/loop transition that reuses the same decoder, no new
  `onVideoDecoderInitialized` callback may arrive, leaving the Decoder/Video information sheets
  showing “unknown”. This is a feature-honesty defect (the decoder is still active).
- Proposed fix (not implemented): only call `noteMediaId`/reset decoder state when the media item
  actually changes (different mediaId), or preserve the decoder status for same-item loop
  transitions; add a unit/device check that looping does not clear the reported decoder.
- Evidence: Emuly SKSTATE samples in `research/4.2-evidence/phase2/emuly/android16/` runs
  (07-player state at 13:02:19 `c2.goldfish.h264.decoder kind=hardware`; later states at 13:52+
  `decoder=none` with playback continuing).

## 4. Not verified / limits

- No physical Android phone: true frame pacing, thermal/battery and hardware decode behaviour
  remain BLOCKED.
- Emuly Android 16 rotation is reset by Emuly's UI automation after a UI-tree fetch; landscape
  jank frames were not measured on Emuly (landscape verified on local Android 11).
- Jank percentages on the software-rendered container have high run-to-run variance; CPU/PSS
  probes and paired median comparisons are the reliable part of this investigation.
