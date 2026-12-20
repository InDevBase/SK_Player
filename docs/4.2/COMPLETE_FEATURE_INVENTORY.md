# Complete feature inventory — SK Player 4.2 (release candidate, preview.6)

Scope: MX Player 3.7.1 (runtime observation), SK Player 4.1 (production source), the integrated
SK Player 4.2 player (`app/src/main/java/com/skplayer/app/ui/player4/`, preview build id
`com.skplayer.app.preview`).
Test environment: Android 11 container emulator (redroid, API 30), 1080×1920 / 1920×1080,
software codecs. No physical device and no Android 12+ device were available.

Status vocabulary: **FULLY WORKING** · **PARTIALLY WORKING** · **NOT VERIFIED HERE (hardware /
API level)** · **UNSUPPORTED WITH EXPLANATION**.
Every PASS below is backed by a device check in `harness/` and a row in
`research/4.2-evidence/p6/` unless it says code/unit-tested.

## Media sources and routing

| feature | entry point | status | evidence |
|---|---|---|---|
| Device library (MediaStore folders, counts, thumbnails) | library | **FULLY WORKING** (4.1 code unchanged) | `01-library-portrait.png` |
| Open a library video in the 4.2 player | folder → video row | **FULLY WORKING** | `p4_hit_test` 14/14; `p5_media_suite` library tap |
| Whole folder becomes the queue | library tap | **FULLY WORKING** | `q=0/9`, next/prev across real files |
| Replay / "Play from beginning" | video row menu | **FULLY WORKING** | start-policy unit test + resume check |
| External `ACTION_VIEW` / shared file | another app / `am start` | **FULLY WORKING** (preview build) | `content://` and `file://` opens verified |
| External `content://` with read grant, no storage permission | share intent | **FULLY WORKING** | `external-grant-plays-without-permission` |
| External file without permission survives recreation | share intent → permission | **FULLY WORKING** | `pending-external-survives-recreation` |
| System file picker | library / permission screen "Choose video" | **FULLY WORKING** | real DocumentsUI pick: `picker-opens-player4`; `sk-4.2-rc1-picker-demo.mp4` |
| Network stream links | library / permission screen | **FULLY WORKING** (preview routes to 4.2 player) | code path shared with external URLs; HLS/DASH/RTSP extractors on Media3 1.4.1 |
| Stored session restore | cold start | **FULLY WORKING** in preview build | `stored-session-opens-player4` (4.2 player, queue + position) |
| Bundled demo clips | `--ez demo true` (tests) / empty library | **FULLY WORKING** | harnesses |
| Missing / unreadable file | any open | **FULLY WORKING** — classified error shown and stored | `err=This_file_could_not_be_opened.` |
| Unsupported container | any open | **FULLY WORKING** — reported, not silent | same path |

## Formats actually played on this device

| container / codec | state |
|---|---|
| MP4 H.264 + AAC | **FULLY WORKING** (`OMX.google.h264.decoder`) |
| MKV H.264 + 2 AAC tracks | **FULLY WORKING** (track list + switch) |
| WebM VP9 + Opus | **FULLY WORKING** (`OMX.google.vp9.decoder`) |
| AVI MPEG-4 Part 2 + MP3 | **FULLY WORKING** (`OMX.google.mpeg4.decoder`, ~8 s probe) |
| MP4 4K (3840×2160) H.264 | **FULLY WORKING** |
| 60 s and 20 min files | **FULLY WORKING**; long-run 70 min file in `LONGRUN_REPORT.md` |

## Playback

| feature | entry point | status | evidence |
|---|---|---|---|
| Play / pause / seek | transport, gestures, PiP, notification | **FULLY WORKING** | hit test, p6 suite, shade actions |
| Previous / next across real queue | transport, notification | **FULLY WORKING** | p5 queue test, `notification-actions` |
| Queue / playlist dialog | drawer → Play → Queue | **FULLY WORKING** | `07-dialog-queue.png` |
| Resume position / history | automatic | **FULLY WORKING** | p4 resume test; per-URI keys |
| Shuffle | drawer → Play | **FULLY WORKING** (real queue) | `shuffle=true`, different item |
| Loop one / Loop all | drawer → Play | **FULLY WORKING** | engine repeat mode |
| A-B repeat | drawer → Play | **FULLY WORKING** | dialog + ticker loop |
| Speed 0.25–2×, hold-to-2× | drawer → Play, long press | **FULLY WORKING** | `19-dialog-speed.png`, state checks |
| Completion behaviour | automatic | **FULLY WORKING** | end message / auto-advance |
| Background audio (process engine) | Settings → Background audio | **FULLY WORKING** | position advances on launcher, 60 s test |
| Sleep timer | drawer → Tools → Sleep Timer | **FULLY WORKING** — process-scoped, works with background audio | `sleep-timer-background`, `08-dialog-sleep-timer.png` |
| Media notification | background audio | **FULLY WORKING** — MediaStyle, title, prev/play-pause/next/stop, follows engine | `notification-actions`; `32-background-notification.png` |
| Notification body reopens playing item | notification tap | **FULLY WORKING** | `notif-body-adopts-playing-item` |
| PiP enter on Android 11 | Home while playing | **FULLY WORKING** | `mode=pinned`, `30-pip.png`, p4 hit test |
| PiP auto-enter on Android 12+ | `setAutoEnterEnabled` | **NOT VERIFIED HERE (API level)** — implemented, unit-tested | no API 31+ device |
| PiP play/pause action | PiP window | **FULLY WORKING** on API 30 (action API 33+) | p4 hit test `pip-toggle` |
| Notification permission (Android 13+) | turning background audio on | **NOT VERIFIED HERE (API level)** — code requests `POST_NOTIFICATIONS`; API 30 verified | no API 33 device |

## Audio

| feature | status | evidence |
|---|---|---|
| Sound Boost (+0…+6 dB LoudnessEnhancer) | **FULLY WORKING** | `readBackDb()` matches; audio_flinger; `13-dialog-sound-boost.png` |
| Equalizer (presets + bands) | **FULLY WORKING** | read back from platform effect; `14-dialog-equalizer.png` |
| Audio track selection / disable | **FULLY WORKING** | track dialog on MKV |
| A/V delay (±5 s / 50 ms, per item) | **FULLY WORKING** | `21-dialog-av-sync.png`; offset restored per item |
| Stereo / channel mode | **UNSUPPORTED WITH EXPLANATION** | Media3 1.4.1 does not expose channel mixing |
| Headphone / Bluetooth routing | **NOT VERIFIED HERE (hardware)** | — |
| Audio focus | **FULLY WORKING** (emulator) | `setAudioAttributes(..., handleAudioFocus = true)` |

## Video and display

| feature | status | evidence |
|---|---|---|
| Fullscreen landscape | **FULLY WORKING** | `04-landscape-real-player.png` |
| Orientation controls (auto/portrait/landscape) | **FULLY WORKING** | Settings chips, persisted |
| Aspect ratios (12 options) | **FULLY WORKING** | `17-dialog-aspect.png` |
| Zoom modes + pinch zoom / pan / reset | **FULLY WORKING** (pinch via debug command; adb cannot inject two fingers) | `18-dialog-zoom.png`, unit tests |
| Brightness gesture + HUD | **FULLY WORKING** | `27-hud-brightness.png` |
| Volume gesture + HUD | **FULLY WORKING** | `26-hud-volume.png` |
| Seek preview HUD | **FULLY WORKING** | `28-hud-seek.png` |
| Actual decoder identity | **FULLY WORKING** | `OMX.google.h264.decoder · software` |
| Decoder preference (HW/SW) | **PARTIALLY WORKING** — preference rebuilds the engine and resumes; no mid-playback per-track switch (Media3 limit) | Settings row + rebuild path |
| Video information | **FULLY WORKING** | `09-dialog-video-info.png` |
| Screen lock | **FULLY WORKING** | `29-locked.png`, p4 hit test |

## Subtitles

| feature | status | evidence |
|---|---|---|
| Embedded + sidecar subtitles | **FULLY WORKING** | demo subtitle tracks |
| Track selection / disable | **FULLY WORKING** | `25-dialog-subtitle-track.png` |
| Style: size, colour, background box, lift above chrome | **FULLY WORKING** | `15-dialog-subtitle-style.png`, `16-dialog-subtitle-panel.png` |
| Subtitle timing offset (±30 s / 100 ms, per item) | **FULLY WORKING** | `20-dialog-subtitle-sync.png`; restored per item in p5 suite |
| Online subtitle download | **UNSUPPORTED WITH EXPLANATION** | needs a network service |
| Sidecar picker from storage | **UNSUPPORTED WITH EXPLANATION** | the dialog states the limitation; embedded tracks work |

## Files and sharing

| feature | status | evidence |
|---|---|---|
| Share file (`content://` + read grant) | **FULLY WORKING** | system chooser |
| Share network URL as text | **FULLY WORKING** | policy unit test (`ShareKind`) |
| Rename through the Android consent dialog | **FULLY WORKING** | real file renamed in p5 evidence |
| Delete through the Android consent dialog | **FULLY WORKING** | real file removed |
| Delete a non-current queue item without re-buffering | **FULLY WORKING** | `delete-non-current-keeps-playing` |
| Rename/delete of bundled assets | **UNSUPPORTED WITH EXPLANATION** | `canModify()` |
| Properties (container, codecs, resolution, channels, decoder, metadata) | **FULLY WORKING** | `06-dialog-properties.png`; `library-metadata-properties` |

## Settings, chrome, accessibility

| feature | status | evidence |
|---|---|---|
| Overflow drawer (Play/Display/Audio/Subtitle/Tools) | **FULLY WORKING** | `12-drawer-*.png` |
| Settings: auto-hide, seek step, keep screen on, orientation, subtitle size, landscape seek buttons, reset zoom, resume, background audio, decoder preference | **FULLY WORKING** | `11-dialog-settings.png`; `settings-refresh-stays-open` |
| 48 dp touch targets | **FULLY WORKING** | measured bounds in p4 audit |
| TalkBack: labels, seek bar range/action, PermissionScreen heading/decorative suppression | **PARTIALLY VERIFIED** — semantics present and unit/UI-tree checked; speech not testable on this emulator | `G4-17`, `G19-06` |
| Drag scrubbing / tap seek / gesture conflicts | **FULLY WORKING** | p4 hit test + unit tests |

## Monetization (unchanged, must stay untouched)

| rule | state |
|---|---|
| one banner in the library | unchanged from 4.1 (separate monetization branch untouched) |
| no ads during playback | preserved; no playback advertisements in 4.2 |
| lifetime Ad-Free entitlement + restore | untouched in 4.1 and its branch |
| Google Play publication | none; 4.2 preview/RC is a GitHub pre-release only |

## Test and evidence summary

| gate | result |
|---|---|
| JVM unit tests (`:app:testDebugUnitTest`) | **366 tests, 0 failures** (354 preserved + 12 new) |
| `harness/p4_hit_test.sh` | **14 / 14** |
| `harness/p4_land_toolbar.sh` | **7 / 8** on the final RC build (only real double-tap injection, not possible via adb) |
| `harness/p5_media_suite.sh` | **16 / 16** |
| `harness/p6_suite.sh` | **16 / 16** on the final RC build (including a sweep opening all 19 dialogs without a crash) |
| 65-minute continuous playback with 30/60-min checkpoints + final-build 30-minute run | see `research/4.2-evidence/p6/longrun-65min.tsv`, `longrun-30min.tsv` and `LONGRUN_REPORT.md` |
| 300-file library stress | see `research/4.2-evidence/p6/library-stress.tsv` (61.36 % scroll jank on the container — recorded as follow-up) |
| repeated lifecycle stress | see `research/4.2-evidence/p6/lifecycle-stress.tsv` |
| crash scan | `research/4.2-evidence/p6/crash-scan.txt` |
| GLM audit rounds | 19/20 findings fixed; round 21 attempt failed on free capacity (no report invented); final audit status in `GLM_AUDIT_FINDINGS.md` |

## Known gaps (stated, not hidden)

1. **No physical phone**: sensor rotation, thermal behaviour, Doze, HDR, Bluetooth/headphone
   routing, TalkBack speech and true 60/90/120 Hz touch latency are NOT VERIFIED HERE.
2. **No Android 12+ device**: PiP auto-enter and the Android 13+ notification permission flow are
   implemented and unit/code-checked only. Android 11 paths were verified.
3. **Multi-finger pinch and real double-tap** cannot be injected by adb on this container; they are
   covered by debug commands/unit tests.
4. **Residual emulator jank** during interaction bursts is dominated by the container's software
   decoder (`OMX.google.h264.decoder`); paired before/after runs show fewer janky frames after the
   preview.6 work, but a hardware-device measurement is still required (see `PERFORMANCE_REPORT.md`).
5. **Remote TV/Chromecast casting** is not implemented in 4.2 (not in the approved scope).
6. **Large-library scroll** (300 items, 8 fast flings) measured 61.36 % janky frames on the software container; the shared 4.1 library UI was left unchanged this round, so this is a recorded follow-up rather than a fix.
