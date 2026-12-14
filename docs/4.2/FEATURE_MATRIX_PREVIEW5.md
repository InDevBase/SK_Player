# Feature matrix — SK Player 4.2 (preview.5)

State of every user-facing capability of the 4.2 player after the real-media round.
`PASS` means a device check exists (harness or adb assertion); `PARTIAL` means it works with a
named limit; `BLOCKED` means it could not be verified here (never reported as pass).

## Media sources

| capability | state | evidence |
|---|---|---|
| Library from MediaStore (folders, counts, thumbnails) | PASS (4.1, unchanged) | library screenshots N01/N02 |
| Open a library video in the 4.2 player | PASS | `resumed=player4.Player4Activity`, `clip=content://…` |
| Whole folder becomes the queue | PASS | `q=0/9`, next/prev move through real files |
| External `ACTION_VIEW` / shared file | PASS (preview build) | six real files opened |
| File picker (`ACTION_GET_CONTENT`) | PARTIAL — still opens the 4.1 player | documented in REAL_MEDIA_INTEGRATION.md §6 |
| Bundled demo clips | PASS (tests only, `--ez demo true`) | harnesses |
| Missing/removed file | PASS — classified error shown and stored | `err=This_file_could_not_be_opened.` |
| Unsupported container | PASS — reported, not silent | same path |

## Formats played on this device

| container | codec | state |
|---|---|---|
| MP4 | H.264 + AAC | PASS |
| MKV | H.264 + 2 AAC tracks | PASS (both tracks listed, switching works) |
| WebM | VP9 + Opus | PASS |
| AVI | MPEG-4 Part 2 + MP3 | PASS (~8 s probe on this container) |
| MP4 3840×2160 | H.264 | PASS |
| MKV 20 min | H.264 | PASS (long-run sample) |

## Playback

| capability | state | evidence |
|---|---|---|
| Play / pause / seek / speed | PASS | hit test + suite |
| Next / previous across the real queue | PASS | `dur 1200021 -> 22000`, back to 1200021 |
| Shuffle | PASS (fixed in G11-01) | shuffle-next picks a different item |
| Loop One / Loop All | PASS (fixed in G11-02) | Loop All advances 0 → 1 |
| A-B repeat | PASS, per item (G11-13 clears it on transition) | dialog + ticker |
| Resume position per item | PASS | 20 024 ms persisted with the chrome hidden |
| History list | PASS | library history row (4.1 store, per-URI keys) |
| Subtitle timing | PASS, per item, ±30 s / 100 ms | `subOffset=500`, restored per item |
| A/V delay | PASS (delay only), per item, +5 s / 50 ms | `avOffset=250` |
| Subtitle style / size / raise | PASS | dialog + caption restyle |
| Audio track selection / disable | PASS | track dialog on the MKV |
| Sound Boost | PASS — effect present in the audio mixer | `audio_flinger`: Loudness Enhancer, session 2169, enabled |
| Equalizer | PASS — effect present in the mixer | `audio_flinger`: Equalizer, session 2169 |
| Stereo / channel mode | UNSUPPORTED, explained in the UI | — |
| HW/SW decoder preference | PASS on rebuild (engine rebuilds and resumes); no mid-playback switch | Settings row |
| Decoder read-back | PASS | `decoder=OMX.google.h264.decoder kind=software` |

## Background and system integration

| capability | state | evidence |
|---|---|---|
| Background audio (process engine) | PASS | position advances on the launcher |
| Media notification with controls | PASS | `id=4201`, 4 actions; PAUSE pauses and the text flips to "Paused" |
| Notification Stop | PASS — pauses and releases only when no screen is attached | G11-04 fix |
| Turning background audio off | PASS — notification + engine released | counts 2 → 0 |
| PiP entry (Android 11 path) | PASS | `mode=pinned` |
| PiP entry (Android 12+ auto-enter) | PARTIAL — implemented and flag verified in code, no 12+ device available | G13-01 fix |
| PiP action play/pause | PASS on API 30 (RemoteAction needs 33+ for the action button) | — |
| Rotation during playback | PASS (logical rotation) | suite: 8308 → 9928 ms |
| Home / return | PASS | suite |
| Process death / recreation | PARTIAL — state restores via prefs; a killed process restarts on the library | — |

## Files and sharing

| capability | state | evidence |
|---|---|---|
| Share the file | PASS (`EXTRA_STREAM` with a read grant) | code + system chooser |
| Rename | PASS with the Android 11 consent dialog | `real_renamed.mp4` on disk after ALLOW |
| Delete | PASS with the consent dialog | `real_vp9.webm` removed after ALLOW |
| Rename/delete of bundled assets | Refused with an explanation | `canModify()` unit test |
| Properties sheet | PASS — real container, codecs, resolution, channels | screenshot N04 |

## Chrome, gestures, accessibility

| capability | state | evidence |
|---|---|---|
| Portrait chrome, transport, seek row | PASS | hit test 14/14 |
| Landscape toolbar, drawer, dialogs | PASS | 7/8 (only the adb double-tap injection fails) |
| Drag scrubbing on the seek bar (absolute) | PASS | geometry published at layout |
| Brightness / volume HUDs | PASS | gesture + HUD state |
| Lock screen in the player | PASS | hit test |
| TalkBack seek action | PARTIAL — semantics exist, speech not testable here | — |
| 48 dp touch targets | PASS (transport, unlock chip) | measured bounds |

## Monetisation

| rule | state |
|---|---|
| one banner in the library | unchanged from 4.1 |
| no ads during playback | unchanged |
| lifetime Ad-Free entitlement | unchanged |

## Known gaps (stated, not hidden)

1. The system picker still routes to the 4.1 player.
2. PiP auto-enter on Android 12+ has no device evidence.
3. Stereo/channel mode and per-track live decoder switching are not offered by Media3 1.4.1.
4. TalkBack speech, thermal, Doze, HDR and Bluetooth behaviour need a physical device.
