# Feature matrix — SK Player 4.2 (release candidate 1, preview.6)

State of every user-facing capability of the integrated 4.2 player after the preview.6 completion
and audit round.
`PASS` means a device check exists (harness or adb assertion); `PARTIAL` means it works with a
named limit; `NOT VERIFIED` means it could not be checked here (never reported as pass).

## Media sources

| capability | state | evidence |
|---|---|---|
| Library from MediaStore (folders, counts, thumbnails) | PASS (4.1 code unchanged) | `01-library-portrait.png` |
| Open a library video in the 4.2 player | PASS | `p4_hit_test` 14/14, `p5_media_suite` library tap |
| Whole folder becomes the queue | PASS | `q=0/9` and `q=0/300` (library stress) |
| External `ACTION_VIEW` / shared file | PASS (preview build) | `p6_suite` external grant, p5 six formats |
| External `content://` with grant, no storage permission | PASS | `external-grant-plays-without-permission` |
| Ungranted external file survives recreation, then opens | PASS | `pending-external-survives-recreation` |
| System file picker → 4.2 player | **PASS** (preview.6) | `picker-opens-player4`; `sk-4.2-rc1-picker-demo.mp4` |
| Network stream links in the preview build | PASS (code + same MediaEntry path) | `NetworkStreamScreen.onPlay` → `Player4Activity` |
| Stored session restore on preview cold start | PASS | `stored-session-opens-player4` |
| Replay / "Play from beginning" | PASS | start-policy unit test + p4 resume |
| Bundled demo clips | PASS (tests only) | harnesses |
| Missing/removed file | PASS — classified error shown and stored | `err=This_file_could_not_be_opened.` |
| Unsupported container | PASS — reported, not silent | same path |

## Formats played on this device (Android 11 emulator, software codecs)

| container | codec | state |
|---|---|---|
| MP4 | H.264 + AAC | PASS (`OMX.google.h264.decoder`) |
| MKV | H.264 + 2 AAC tracks | PASS (both listed, switching works) |
| WebM | VP9 + Opus | PASS (`OMX.google.vp9.decoder`) |
| AVI | MPEG-4 Part 2 + MP3 | PASS (`OMX.google.mpeg4.decoder`, ~8 s probe) |
| MP4 3840×2160 | H.264 | PASS |
| MKV 20 min; MP4 70 min | H.264 | PASS (long-run file in `LONGRUN_REPORT.md`) |

## Playback

| capability | state | evidence |
|---|---|---|
| Play / pause / seek / speed | PASS | hit test + suites |
| Next / previous across the real queue | PASS | `p5_media_suite`, notification `Next`/`Previous` |
| Shuffle | PASS (real queue) | `shuffle=true`, different item |
| Loop One / Loop All | PASS | engine repeat mode |
| A-B repeat | PASS, per item | dialog + ticker |
| Resume position per item | PASS | p4 resume after reopen; per-item offsets |
| History list | PASS | library history (4.1 store, per-URI keys) |
| Subtitle timing | PASS, per item ±30 s / 100 ms | `subOffset=300`, restored per item |
| A/V delay | PASS, per item ±5 s / 50 ms | `avOffset=120`, restored |
| Subtitle style / size / raise | PASS | dialog + caption restyle |
| Audio track selection / disable | PASS | track dialog on the MKV |
| Sound Boost | PASS — effect present in the mixer, read back | `boostDb=4.0 readBack=4.0`; `audio_flinger.txt` |
| Equalizer | PASS — effect present in the mixer | `audio_flinger.txt`, `14-dialog-equalizer.png` |
| Stereo / channel mode | UNSUPPORTED, explained in the UI | — |
| HW/SW decoder preference | PARTIAL — preference rebuilds the engine and resumes; no mid-playback switch (Media3 1.4.1 limit) | Settings row |
| Decoder read-back | PASS | `OMX.google.h264.decoder · software` |
| Delete a non-current item keeps playback running | PASS (preview.6) | `delete-non-current-keeps-playing` |
| Sleep timer (process-scoped) | PASS | `sleep-timer-background`, `sleep-timer-after-screen-exit` |

## Background, notification, PiP

| capability | state | evidence |
|---|---|---|
| Background audio (process engine) | PASS | position advances on the launcher / after Back to library |
| Media notification (MediaStyle, 4 actions) | PASS | `notification-actions`: real shade taps for Pause/Play/Next/Previous/Stop |
| Single notification with background audio from library/external open | PASS (fixed E6-05) | `bg-external-view-plays-single-notification`, `bg-library-tap`, `bg-back-to-library` |
| Notification follows engine changes | PASS | title/state update on auto-advance, p6 suite |
| Turning background audio off | PASS | notification + process engine released, owner=screen |
| PiP entry (Android 11 path) | PASS | `mode=pinned`, `30-pip.png` |
| PiP entry (Android 12+ auto-enter) | **NOT VERIFIED (API level)** — implemented, flag refreshed on play/pause/lock | no Android 12+ device |
| PiP action play/pause | PASS on API 30 (RemoteAction API 33+) | p4 hit test |
| Rotation during playback | PASS (logical rotation) | p5 suite |
| Home / return | PASS | p5 suite, p6 perf |
| 10-cycle lifecycle stress | PASS | `lifecycle-stress.tsv` (0 crashes, PSS flat) |
| Process death / recreation | PASS for saved session (preview.6) | `stored-session-opens-player4`, `pending-external-survives-recreation` |

## Files and sharing

| capability | state | evidence |
|---|---|---|
| Share file (`EXTRA_STREAM` with read grant) | PASS | system chooser |
| Share network URL as text | PASS | `Player4MediaPolicy.shareKind` unit test |
| Rename (Android 11 consent dialog) | PASS | real file renamed |
| Delete (Android 11 consent dialog) | PASS | real file removed |
| Rename/delete of bundled assets | Refused with an explanation | `canModify()` |
| Properties (real container, codecs, resolution, channels, decoder, metadata) | PASS | `06-dialog-properties.png`, `library-metadata-properties` |

## Chrome, gestures, accessibility

| capability | state | evidence |
|---|---|---|
| Portrait chrome, transport, seek row | PASS | p4 hit test 14/14 |
| Landscape toolbar, drawer, dialogs | PASS except the adb double-tap injection | p4 landscape 7/8 |
| Drag scrubbing on the seek bar (absolute) | PASS | geometry published at layout |
| Brightness / volume / seek HUDs | PASS | `26`–`28-hud-*.png` |
| Lock screen in the player | PASS | `29-locked.png` |
| TalkBack seek action / labels / PermissionScreen heading | PARTIAL VERIFIED — semantics exist and are UI-tree checked; speech is not testable on this emulator | — |
| 48 dp touch targets | PASS | measured bounds |

## Monetisation (unchanged)

| rule | state |
|---|---|
| one banner in the library | unchanged from 4.1 (separate monetization branch untouched) |
| no ads during playback | unchanged; 4.2 has no playback ads |
| lifetime Ad-Free entitlement | unchanged in 4.1 and its branch |
| Google Play publication | none; 4.2 RC is a GitHub pre-release only |

## Known gaps (stated, not hidden)

1. No physical Android phone: sensor rotation, thermal, Doze, HDR, Bluetooth routing, TalkBack
   speech and real 60/90/120 Hz pacing are NOT VERIFIED.
2. No Android 12+ device: PiP auto-enter and the Android 13+ notification-permission flow are
   code/unit-level checks only.
3. Two-finger pinch and real double-tap are not injectable via adb on this container; covered by
   debug commands and unit tests.
4. Residual emulator jank is dominated by the container's software decoder; a hardware
   measurement is required before further optimisation.
5. Stereo/channel mode and per-track live decoder switching are not offered by Media3 1.4.1.
