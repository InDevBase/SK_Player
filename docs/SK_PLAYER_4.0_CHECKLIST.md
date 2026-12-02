# SK PLAYER 4.0 — CHECKLIST

Status: the **P1e engine layer is implemented** on `develop/4.0` (see
`WORK_PROGRESS.md` Session 6). Everything else is **PENDING**, and every item that
needs hardware stays **BLOCKED** until a real device runs it. The production
release gate (`docs/SK_PLAYER_4.0_MASTER_PLAN.md` §4) is unchanged and NOT met.

State legend: DONE = implemented and JVM-verified · PARTIAL = shipped but not
complete or not device-verified · PENDING = not started · BLOCKED = needs a device
or a decision the project cannot make alone.

Legend: TARGET = feature, ACCEPT = acceptance criterion, HOW = verification.

## A. Interaction layer (familiar MX-style)

| ID | Target | Accept | How |
|---|---|---|---|
| A-01 | Single visible play/pause, centre only when chrome hidden | no duplicate controls at any moment | Compose UI test |
| A-02 | Width-aware transport deck, 320 dp minimum | all targets ≥ 48 dp, no clipping | JVM layout test + device |
| A-03 | Brightness gesture with real system fallback | value 0.01–1, survives auto-brightness | device walkthrough |
| A-04 | Volume gesture with mute toggle | media stream only, no notification spam | device |
| A-05 | Bounded horizontal seek | ±90 s window, clamp, preview | JVM + device |
| A-06 | 2D double-tap validation | same zone, ≤ 48 dp apart, ≤ 300 ms | JVM |
| A-07 | Pinch zoom/pan persistence | survives lock, control hide, rotation | device |
| A-08 | Long-press 2× with restore | never triggers tap, restores chosen speed | JVM + device |
| A-09 | Lock: no exit, no gestures, clear unlock | Back blocked, unlock reachable | device + TalkBack |
| A-10 | Auto-hide policy | suspended during every gesture/panel/menu | JVM + device |
| A-11 | Motion/rotation control | Auto/Landscape/Portrait persisted | device |
| A-12 | Immersive + cutout handling | no content under bars/notch | device |

## B. Decoding

| ID | Target | Accept | How | State |
|---|---|---|---|---|
| B-01 | Hardware decode preferred | MediaCodec chosen when supported | `dumpsys media.metrics` | PARTIAL — `DecoderPolicy` prefers hardware and explains it in the settings sheet; device confirmation BLOCKED |
| B-02 | Software fallback | plays when hardware unavailable | device with forced setting | PARTIAL — platform software selection is policy-tested; runtime path BLOCKED |
| B-03 | Automatic decoder fallback | failure retried once, remembered per file | instrumented + device | PARTIAL — retry is an ordinary re-prepare with Media3's own decoder fallback enabled (`setEnableDecoderFallback(true)`); the app does **not** select the fallback codec (B-12). Unit-tested; on-device proof BLOCKED |
| B-04 | Codec gap report | every codec row of the matrix has a device result | `DEVICE_CODEC_RESULTS.md` | BLOCKED — no device |
| B-05 | 10-bit HEVC | plays on supported hardware | device clip set | PARTIAL — 10-bit handling in `DecoderPolicy` tested; playback BLOCKED |
| B-06 | Exotic audio (AC-3/DTS) | plays or documented per device | device clip set | BLOCKED — no Media3 audio extension is shipped |
| B-07 | Structured failure classification | each Media3 error maps to a specific, sanitised message | `PlaybackEngineTest` | DONE — 8 kinds, JVM-tested |
| B-08 | No fake decoder modes | the UI never offers a mode the engine cannot honour | code review + `DecoderPolicy.describe` test | DONE |
| B-09 | State preserved across a re-prepare | position/playing/subtitle restored, near-end restarts | `PlaybackEngineTest` | DONE (policy) — device feel BLOCKED |
| B-10 | No retry loop | at most one automatic re-prepare per video | `PlaybackEngineTest` | DONE |
| B-11 | Every player call behind `PlaybackBackend` | UI compiles without an `ExoPlayer` reference | code review | PARTIAL — construction, release, failure classification and decoder reporting go through the backend; PlayerView binding, track selection and position/duration reads still use the handle |
| B-12 | Software-preferred decoder retry | a retry applies a `MediaCodecSelector` order instead of relying on engine fallback | instrumented + device | PARTIAL — a real `MediaCodecSelector` (`DecoderSelectorFactory`) built on `DecoderPolicy.selectionOrder` is installed at construction; applying it to a running engine (the actual retry) still needs the player rebuild + device proof |
| B-13 | Active decoder reported from the engine | the details sheet shows the decoder Media3 actually initialised, or "not reported yet" | `PlaybackEngineTest` + device | DONE (policy/classification) — device confirmation BLOCKED |
| B-14 | No raw exception text reaches the user | every failure path uses a predefined sentence | `PlaybackEngineTest` | DONE |
| B-15 | Retry cannot leak across media items | a stale failure never re-prepares the next queue item | `PlaybackEngineTest` | DONE |
| B-16 | Decoder enumeration never on the UI thread | `prefetch()` on IO only, `cachedOrNull()` on the UI | code review | DONE |

## C. Subtitles

| ID | Target | Accept | How |
|---|---|---|---|
| C-01 | SRT/VTT rendering | matches reference timing | device screenshots |
| C-02 | ASS/SSA via libass (ISC) | full styling, embedded fonts | reference sample set |
| C-03 | Subtitle sync ±5 s | offset applied live, reset | device | PARTIAL — implemented through a `SubtitleDecoderFactory` wrapper (`ShiftingSubtitleDecoder`); offset bounded/quantised and unit tested; lip-sync BLOCKED |
| C-04 | Styling (size/colour/outline/position) | persisted, applies immediately | Compose + device | PARTIAL — implemented against Media3 `SubtitleView` (`SubtitleStyling`): size, colour, bold, box, height, embedded-style toggle; visual result BLOCKED |
| C-05 | Subtitle OFF does not leak across files | override cleared on load | JVM policy + device |
| C-06 | Bitmap subtitles (PGS/VOBSUB) | supported or explicitly documented | device |

## D. Audio

| ID | Target | Accept | How |
|---|---|---|---|
| D-01 | Audio sync offset | ±5 s, persisted per file | device | PARTIAL — real `DelayAudioProcessor` (silence prefix) in the sink chain, 5 JVM tests on the production PCM path; audible result BLOCKED. Negative offsets reported unsupported |
| D-02 | Equalizer | 5–10 bands, presets, off by default | device |
| D-03 | Background audio | continues with screen off after opt-in | device |
| D-04 | MediaSession | notification/lockscreen controls work | device | PARTIAL — `PlaybackService` (MediaSessionService) wraps the single engine, notification via `DefaultMediaNotificationProvider`, controller access restricted; **device verification BLOCKED** |
| D-05 | Audio focus / becoming noisy | pauses on call/unplug | device |
| D-06 | Track selection labels | language + codec, check on active | Compose |

## E. Media features

| ID | Target | Accept | How | State |
|---|---|---|---|---|
| E-01 | Seek-bar thumbnails | p95 ≤ 150 ms, memory ≤ 24 MB | macrobenchmark | PARTIAL — `ThumbnailExtractor` (MediaMetadataRetriever, IO dispatcher, cancellation, 16 MB LruCache) wired to the scrub preview; latency/memory BLOCKED |
| E-02 | Playlist queue | order, next/prev, repeat, survives rotation | JVM + device | PARTIAL — `PlaylistQueue` policy (10 tests) + `PlaybackQueueManager` on the single engine + persistence + library population + Queue sheet (reorder/shuffle/repeat/remove); device run BLOCKED |
| E-03 | A-B repeat | loop exactly A–B, markers visible, clear | JVM + device | PARTIAL — `AbRepeatState`/`AbRepeatKeys` implemented and unit-tested (11 cases): <1 s segments refused, overshoot tolerance, per-media storage key, malformed storage decodes to none. Markers in the UI and the loop wiring are NOT done (UI frozen until device verification). |
| E-04 | Resume history | bounded, hashed, completed markers | JVM |
| E-05 | Session restore | process death reopens the video at its position | device |
| E-06 | Library | folders, search, sort, continue watching, hidden privacy | JVM + device |
| E-07 | Network streams | http/https/hls/dash/rtsp kept, warnings intact | device |

## F. Quality and release

| ID | Target | Accept | How |
|---|---|---|---|
| F-01 | Performance budgets | Master Plan §6.4 | macrobenchmark |
| F-02 | Accessibility | TalkBack, 200 % font, focus order | device |
| F-03 | Security | no credential/token exposure, sanitised errors | JVM + review |
| F-04 | Licence compliance | `LICENSE_COMPATIBILITY.md` §4 signed | review |
| F-05 | Signing | upgrade from 3.5 verified with the original/authorized key | device |
| F-06 | Build | clean debug/release/instrumented, lint 0/0 | CI |
| F-07 | Docs | ADR, codec results, release notes updated | review |

## Gate rule

An item becomes PASS only with its "How" evidence recorded. Device-dependent
items stay BLOCKED until executed on hardware, exactly as in the 3.5 audit.
