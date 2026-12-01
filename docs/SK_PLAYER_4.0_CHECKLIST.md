# SK PLAYER 4.0 — CHECKLIST

Status: **PENDING** for every item. Nothing here is implemented or verified in
this cycle; the 4.0 gate is open only after the 3.5 device verification pass
(`docs/SK_PLAYER_4.0_MASTER_PLAN.md` §4).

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

| ID | Target | Accept | How |
|---|---|---|---|
| B-01 | Hardware decode preferred | MediaCodec chosen when supported | `dumpsys media.metrics` |
| B-02 | Software fallback | plays when hardware unavailable | device with forced setting |
| B-03 | Automatic decoder fallback | failure retried once with fallback, remember per file | instrumented + device |
| B-04 | Codec gap report | every codec row of the matrix has a device result | `DEVICE_CODEC_RESULTS.md` |
| B-05 | 10-bit HEVC | plays on supported hardware | device clip set |
| B-06 | Exotic audio (AC-3/DTS) | plays or documented per device | device clip set |

## C. Subtitles

| ID | Target | Accept | How |
|---|---|---|---|
| C-01 | SRT/VTT rendering | matches reference timing | device screenshots |
| C-02 | ASS/SSA via libass (ISC) | full styling, embedded fonts | reference sample set |
| C-03 | Subtitle sync ±5 s | offset applied live, reset | device |
| C-04 | Styling (size/colour/outline/position) | persisted, applies immediately | Compose + device |
| C-05 | Subtitle OFF does not leak across files | override cleared on load | JVM policy + device |
| C-06 | Bitmap subtitles (PGS/VOBSUB) | supported or explicitly documented | device |

## D. Audio

| ID | Target | Accept | How |
|---|---|---|---|
| D-01 | Audio sync offset | ±5 s, persisted per file | device |
| D-02 | Equalizer | 5–10 bands, presets, off by default | device |
| D-03 | Background audio | continues with screen off after opt-in | device |
| D-04 | MediaSession | notification/lockscreen controls work | device |
| D-05 | Audio focus / becoming noisy | pauses on call/unplug | device |
| D-06 | Track selection labels | language + codec, check on active | Compose |

## E. Media features

| ID | Target | Accept | How |
|---|---|---|---|
| E-01 | Seek-bar thumbnails | p95 ≤ 150 ms, memory ≤ 24 MB | macrobenchmark |
| E-02 | Playlist queue | order, next/prev, repeat, survives rotation | JVM + device |
| E-03 | A-B repeat | loop exactly A–B, markers visible, clear | JVM + device |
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
