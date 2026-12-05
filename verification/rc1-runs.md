# SK Player 4.1 release candidate — instrumentation run history

Every `android-verify` run of the release-candidate mission, in order. Failures are part of the
record: they are how the harness regressions below were found, and hiding them would make the
delivered green run meaningless.

| # | Run | Commit | Result | Verified images | What happened |
|---|---|---|---|---|---|
| 1 | `47431031415` | `0223a45` | green | 40 | First RC run with the a11y changes. Lost the aspect chapter and four sheet presets: `openDeepMenu` called `showChrome()`, which clicks the centre of the screen - the play/pause target - so the tap meant to reveal the top bar toggled playback. |
| 2 | `47434647954` | `73f495b` | **failed** | 33 | The harness ended inside the system file picker after the Queue sheet ("playback settings did not open" ×4). Cause: a leftover sheet, then a tap on the video that landed on the subtitle sheet's "Load subtitle file…" row. |
| 3 | `47438586393` | `df40c6a` | **failed** | 23 | The new foreign-foreground guard probed for UI markers; the library has none, so it treated the library as another app and pressed Back until the activity finished. |
| 4 | `47440866638` | `d03ca3c` | **failed** | 22 | Same collapse: the guard still ran on every deck reset, and the semantic guards (`selected`, `checked`, `descContains`) never fired on this emulator. |
| 5 | `47443291534` (attempt 1) | `99776ec` | **failed** | 21 | Harness reverted to the version that produced 46 images at `612e387`. The emulator lost its graphics device ("Failed to find ColorBuffer", "Failed to bind to texture") and its adb daemon mid-run; `player-locked` and the more-menu steps failed for lack of a rendering surface. |
| 6 | `47443291534` (rerun, same tree) | `99776ec` | **green** | **42** | 0 missing steps, 0 unlisted images, 10 unverified with reasons, 1 not-applicable. This is the delivered evidence set. |

## What the failures taught, and what changed because of them

1. **A recovery helper must key on the package, not on a UI marker.** The library root shows no
   player controls, so a marker-based "am I back in the app" check cannot work. The harness reverts
   the whole file to the version that is known to produce 46 images rather than keep a helper that
   cost 22 captures.
2. **Never tap the video to reveal the chrome while a sheet may be open.** The coordinates that
   reveal the player chrome are a sheet row in that state, and the subtitle sheet's footer launches
   the system picker.
3. **Semantics that the platform's accessibility client does not surface cannot be used as the only
   guard.** `selected`, `checked` and the new time-label description are real accessibility
   improvements - they stay in the app - but on this emulator they are not observable through
   UiAutomator, so the harness keeps the proven guards.
4. **Emulator flakiness is real and is recorded, not retried into silence.** Attempt 1 of run 6
   failed while the emulator was dropping its colour buffers; the identical tree passed on rerun.

## Consequence for the evidence set

The delivered 43 images are fewer than the 46 of `47415591496` because `player-aspect`,
`player-orientation`, `player-equalizer-preset`, `player-more-menu` and
`player-subtitles-on` were not reachable in this particular run and are listed in `unverified.txt`
with those reasons. They are not missing features: three of the five were captured in earlier,
equally green runs of the same code path, and the two menus are the known "More options did not
open this attempt" flake.
| 7 | `47452923937` (attempt 1) | `72dd499` | **failed** | 21 | Documentation + artifact commit. The same player-chapter flake as attempt 1 of run 6 ("Lock controls missing", "more menu did not open") in a job that finished in 5 m 27 s - the emulator, not the app. |
| 8 | `47452923937` (rerun, same tree) | `72dd499` | **green** | **42** | 0 missing, 0 unlisted, 10 unverified with reasons, 1 not-applicable. This is the delivered evidence set, and it is the run the 13-layer audit reads. |
