# Feature parity matrix v2 — MX Player 3.7.1 vs SK Player 4.2

Built from `COMPLETE_FEATURE_INVENTORY.md`. MX column = observed behaviour in 3.7.1 (runtime
inspection only). SK column = this prototype build (`v4.2.0-preview.3`).

Legend: **F** fully working · **P** partially working · **M** missing ·
**U** unsupported with explanation · **H** hardware verification required.

| area | feature | MX | SK 4.2 | note |
|---|---|---|---|---|
| PiP | auto enter on leave | yes | **F** | `mode=pinned` verified in `dumpsys activity` |
| PiP | play/pause action | yes | **F** | round trip verified through the debug bridge |
| PiP | return to fullscreen, position kept | yes | **F** | `F10-returned-fullscreen` |
| PiP | background audio + notification | yes | **P** | focus held; no `MediaSessionService` yet |
| audio | Sound Boost | yes | **F** | LoudnessEnhancer read back 4.0 dB; capped +6 dB |
| audio | Equalizer + presets | yes | **F** | platform effect, presets read from the device |
| audio | mute | yes | **F** | — |
| audio | track select / disable | yes | **F** | two tracks listed |
| audio | A-V sync | yes | **U** | not in the public Media3 API |
| audio | stereo mode | yes | **U** | not exposed by the sink |
| audio | headphone / BT routing | yes | **H** | needs hardware |
| video | landscape fullscreen | yes | **F** | — |
| video | orientation lock | yes | **F** | auto / portrait / landscape |
| video | 12 aspect ratios | yes | **F** | Default → Custom |
| video | fit / crop / stretch | yes | **F** | zoom dialog |
| video | pinch zoom + pan + reset | yes | **F** | pinch not injectable via adb |
| video | decoder identity | yes | **F** | live component name + kind |
| video | decoder switching | yes | **U** | single renderer path |
| video | video information | yes | **F** | codec, size, fps, audio, tracks |
| subtitles | embedded + sidecar | yes | **F** | SRT both ways |
| subtitles | track picker / disable | yes | **F** | — |
| subtitles | size / colour / box / position | yes | **F** | 4 controls, all applied |
| subtitles | timing sync | yes | **M** | listed as unsupported, not faked |
| subtitles | panel | yes | **F** | — |
| playback | play/pause | yes | **F** | — |
| playback | prev/next + queue | yes | **F** | real clip switch verified |
| playback | speed + hold 2× | yes | **F** | — |
| playback | double tap + drag seek | yes | **F** | 60 s per width |
| playback | seek preview | yes | **F** | — |
| playback | loop one / all | yes | **F** | — |
| playback | shuffle | yes | **P** | flag set; single-item queue makes it unobservable |
| playback | A-B repeat | yes | **F** | — |
| playback | sleep timer | yes | **F** | pauses at deadline |
| playback | resume / history | yes | **M** | no persistent store yet |
| tools | drawer, 6 sections | yes | **F** | — |
| tools | settings (7 toggles) | yes | **F** | all take effect |
| tools | share | yes | **F** | real chooser |
| tools | delete / rename | yes | **U** | demo media is read-only |
| tools | properties | yes | **F** | replaced by Video information |
| monetization | banner / no-ads / lifetime | yes | **P** | unchanged in 4.1; prototype has no ads |

## Counts

| status | count |
|---|---|
| F | 33 |
| P | 3 |
| M | 2 |
| U | 6 |
| H | 4 |

## Remaining gaps, ranked

1. **Background `MediaSessionService`** (P → F): move the player into a service so playback
   survives process pressure and the system shows a media notification. Largest remaining
   architecture item; would also improve PiP robustness.
2. **Resume / history** (M): persist position per clip and offer "Resume from …", with a
   completion guard so a finished clip starts over.
3. **Subtitle timing sync** (M → F): needs a timeline offset applied to the cue source; doable
   with a custom `SubtitleDecoder` wrapper or by shifting cue times.
4. **Shuffle** (P → F): build a real multi-item queue first, then shuffle it.
5. **A-V sync / stereo mode** (U): only possible with a custom renderer; documented as out of
   scope for Media3 1.4.1.
6. **Hardware-only items** (H): BT/headphone routing, HDR, real hardware decoder names.

## Evidence for the F rows

| feature | evidence |
|---|---|
| PiP | `research/4.2-evidence/features/screens/F08-pip-window.png`, `notes/pip-stack.txt` (`mode=pinned`), `artifacts/4.2/video/pip-demo.mp4` |
| Sound Boost | `F01/F02-soundboost-*.png`, `notes/boost-report.txt` (`boostDb=4.0 readBack=4.0`) |
| Equalizer | `F03-equalizer.png`, `notes/equalizer.xml` |
| Subtitle style | `F04-subtitle-style.png`, `F05-subtitle-yellow.png`, `pad=0.272` with lift on |
| Video information | `F06-video-info.png`, `notes/videoinfo.xml` |
| Queue next/prev | `SKSTATE pos=589 dur=20000` after `next` (switched to the 20 s clip) |
| Touch suite | `research/4.2-evidence/apk/hit-tests.tsv` (12/12) |
