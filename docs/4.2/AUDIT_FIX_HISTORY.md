# Audit fix history — feature round (preview.3)

Every row was reproduced before the fix and re-verified afterwards on the device or in a unit test.
"Verified by" is the actual command or capture, not a claim.

| id | severity | defect | root cause | fix | verified by |
|---|---|---|---|---|---|
| G-01 | HIGH | Sound Boost and the equalizer did nothing (`session=0`) | `attach()` only ran from `onAudioSessionIdChanged`, which fired before the listener existed | attach on `STATE_READY` and right after `prepare()`; added `readBackDb()` | `SKSTATE … session=585 boostDb=4.0 readBack=4.0 eq=true` |
| G-02 | HIGH | PiP impossible, then uncontrollable | no `supportsPictureInPicture`, no params, no action receiver | manifest flag + `pipParams()` with a play/pause `RemoteAction` + receiver | `dumpsys … mode=pinned`; `pip-toggle` → `playing=false`; `pip-demo.mp4` |
| G-03 | MEDIUM | chrome would render inside the PiP window | chrome alpha depended only on `chromeVisible && !locked` | `PipPolicy.chromeVisible(...)` | `FeatureRoundTest.chromeStandsDownInPipAndWhenLocked` |
| G-04 | MEDIUM | menu rows that did nothing (Share, Stereo mode, AV sync) | placeholder `SpecOnly` panels | real share chooser; the two Media3 limits are labelled **UNSUPPORTED WITH EXPLANATION** | inventory shows 0 placeholder rows; `Dialogs.kt` dispatch table |
| G-05 | MEDIUM | library taps and Back broken after the activity rewrite | empty `onOpenClip`, no `BackHandler` | real `openClip`/`exitPlayer` + `BackHandler` | hit test `reentry-play-toggle` PASS |
| G-06 | LOW | equalizer would not compile | API takes `Short`, code passed `Int`/`ShortRange` | `eqBandMin/eqBandMax: Short`, conversions at the boundary | `:playerdemo:assembleDebug` |
| G-07 | LOW | audio focus not explicit | default attributes | `setAudioAttributes(USAGE_MEDIA, MOVIE, handleAudioFocus = true)` | source + `PlayerState.kt` |
| G-08 | MEDIUM | no background media session | playback lives in the activity | **not fixed** — scheduled as P-6 | documented as PARTIALLY WORKING |
| G-09 | LOW | no resume position | no persistent store | **not fixed** — recorded as UI ENTRY POINT MISSING | inventory row |
| G-10 | LOW | shuffle unobservable | one-item demo queue | **not fixed** — needs a multi-item queue | inventory row |

## Regression gates after every fix

| gate | result |
|---|---|
| `:playerdemo:testDebugUnitTest` | 18 tests, 0 failures (5 new) |
| `:app:testDebugUnitTest --rerun-tasks` | 335 tests, 0 failures (production untouched) |
| `apk_hit_test.sh` | 12/12 PASS |
| `apk_audit.py --only portrait` | 29/29 |
| `apk_audit.py --only landscape` | 14/14 |
| `git diff develop/4.1 -- app/` | 0 files |
