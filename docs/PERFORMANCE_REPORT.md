# SK PLAYER 3.5 — PERFORMANCE REPORT

## 1. Measurement status

**Runtime performance is UNVERIFIED.** This environment has no emulator
(`/dev/kvm` missing) and no connected device, so no frame timing, startup time,
memory or battery figures exist. Nothing in this report is an estimate of
runtime behaviour; values that could be measured statically are marked
MEASURED, everything else is BLOCKED with the exact method to run on a device.

Host: arm64 Linux container, OpenJDK 17, Gradle 8.7, aapt2 under qemu-x86_64
emulation (which is why build times are not comparable to a developer machine).

## 2. MEASURED — artifact and build figures

| Metric | 3.4 baseline | 3.5 | Change |
|---|---|---|---|
| Debug APK size | 19,743,685 bytes | 19,582,087 bytes (release candidate) | −177,982 bytes (−0.9 %) |
| Release APK size (unsigned) | not stored in repo | 13,759,142 bytes | — |
| DEX/resource tasks | 35 actionable tasks | 123 (clean full verification) | — |
| Unit tests | 20 | 168 | +137 |
| Lint findings | 20 warnings / 0 errors | 0 warnings / 0 errors | resolved |

The APK did not grow: no new runtime dependency was added. The release
candidate is +32,820 B over the stability snapshot purely from the round-5 code
(sanitiser rewrite, session summary), still below the 3.4 baseline. The only new
dependencies are `androidTest`-scoped (Compose UI test, JUnit ext, test runner)
and they are not packaged in the application APK.

## 3. BLOCKED — runtime measurements and how to obtain them

| # | Metric | Target | Method on device |
|---|---|---|---|
| P4-047 | Cold start | ≤ 1.2 s to first frame | `adb shell am start -W -n com.skplayer.app/.MainActivity`, 5 runs, report median |
| P4-048 | Local video start | ≤ 700 ms from tap to first frame | Macrobenchmark `StartupTimingMetric` or screen recording frame count |
| P4-049 | Seek latency | ≤ 250 ms to visible frame | `ExoPlayer.getCurrentPosition()` delta + frame capture |
| P4-050 | Dropped frames | 0 dropped during steady playback | `adb shell dumpsys gfxinfo com.skplayer.app` / `MediaCodec` stats |
| P4-051 | UI jank | < 1 % janky frames while controls animate | `dumpsys gfxinfo` framestats + Macrobenchmark `FrameTimingMetric` |
| P4-052 | Memory in prolonged playback | stable, no monotonic growth over 30 min | `adb shell dumpsys meminfo com.skplayer.app` every 5 min |
| P4-053 | Memory recovery on exit | returns to ±10 % of pre-playback | `dumpsys meminfo` before/after |
| P4-054 | Leaks | no retained Activity/Player after 10 open/close cycles | LeakCanary debug build or heap dump in Android Studio |
| P4-056 | Large library scrolling | ≥ 55 fps with 1,000 videos | Macrobenchmark `FrameTimingMetric` on a seeded library |
| P4-057 | Repeated switching | no slowdown after 50 switches | timings of `PlayerScreen` creation + `dumpsys meminfo` |
| P4-058 | Long network playback | no buffer stall in 30 min, memory stable | stream a 30 min HLS source while logging `PlaybackException` |
| P4-060 | Battery/CPU | < 3 % CPU overhead vs raw ExoPlayer | Battery Historian / `dumpsys batterystats` |
| P4-062 | Recomposition | no recomposition storm while controls hide/show | Layout Inspector recomposition counts or `Recomposer` tracing |

Hardware, media specification, duration and method must be recorded with each
run; the template is in TEST_MATRIX.md §4.

## 4. Design-level performance evidence (code, not measurement)

| Area | Measure present | Evidence |
|---|---|---|
| Thumbnails | `LruCache` capped at 24 MB by `byteCount`, loaded on `Dispatchers.IO` at 384×216 | `VideoThumbnail.kt` |
| Media scanning | MediaStore query on `Dispatchers.IO`, cached in `VideoRepository` | `VideoRepository.kt` |
| Lists | `LazyColumn`/`LazyRow` with stable keys, single `LazyListState` per list | `LibraryScreen.kt` |
| Player polling | one 500 ms UI coroutine, writes only on real change | `PlayerScreen.kt` |
| Resume checkpoint | one 5 s coroutine while playing, cancelled with the composition (BUG09) | `PlayerScreen.kt` |
| History bound | newest 500 records only, pruned during the IO scan | `PlaybackHistory.prune` |
| Folder naming | one grouping pass instead of O(folders × videos) key rebuilds | `LibraryScreen.kt` |
| Hash formatting | direct hex table instead of `String.format` per byte | `HistoryKeys.kt` |
| Animation | 130–180 ms fades, one scale animation, `AnimatedVisibility` | `PlayerScreen.kt` |
| Background work | none: no services, jobs or alarms; only a headphone receiver and a 5 s checkpoint while the player is composed | `PlayerScreen.kt`, `AndroidManifest.xml` |
| Screenshots | one bitmap per capture, recycled on every path, OOM guarded | `PlayerScreen.kt` |
| Library refresh | cache invalidated via `ContentObserver`, no polling | `LibraryScreen.kt` |

## 5. Regression risk

| Risk | Assessment |
|---|---|
| Gesture policy change (fixed 90 s window) | Low: pure maths + unit tests, user-visible only as more predictable seeking |
| History key migration | Low: one-time read migration, legacy keys removed only after a successful copy |
| Lifecycle pause on `ON_STOP` | Low: matches 3.4 expectations (no background service), PiP excluded |
| Subtitle bottom padding | Low: layout-only, no effect on decode |
| Extra `ContentObserver` | Low: registered only while the library is composed, unregistered on dispose |

No measured regression can be claimed or excluded without the device runs in §3.
