# Integration master plan — prototype → production

Goal: carry the verified 4.2 player into the real SK Player app **without** touching the stable
4.1 branch, the approved home/library design, or the monetization contracts.

## 1. What exists today

| layer | location | state |
|---|---|---|
| production app (4.1 baseline) | `app/` on `develop/4.1` | frozen; 335 unit tests |
| playback prototype | `playerdemo/` on `develop/4.2` | this work: chrome, gestures, PiP, audio FX, dialogs |
| player engine | Media3 1.4.1 in both | identical dependency versions |
| library/home | `app/` UI, untouched; prototype has a stand-in launcher | approved design preserved |

## 2. Mapping plan (file by file)

| prototype file | production destination | action |
|---|---|---|
| `Metrics.kt`, `DesignTokens.kt`, `ToolbarMath.kt`, `PlayerMath.kt`, `PipPolicy.kt` | `app/src/main/java/com/skplayer/app/ui/player/` | copy as-is (pure, no demo deps) |
| `PlayerScreen.kt` (chrome, bands, HUD, gesture wiring) | `ui/player/PlayerChrome.kt` | extract composables; replace demo `PlayerState` calls with the production player holder |
| `SeekBar.kt` | `ui/player/SeekBar.kt` | copy; point at production position flow |
| `Dialogs.kt`, `PlayerDialogsExtra.kt` | `ui/player/PlayerDialogs.kt` | copy; wire to production track/zoom APIs |
| `PlayerGestures.kt`, `ChromeTap.kt` | `ui/player/Gestures.kt`, `ChromeHitTest.kt` | copy; keep single-resolver design |
| `AudioEnhance.kt` | `playback/AudioEffects.kt` | copy; attach to the production `ExoPlayer` session |
| `DebugBridge.kt` | debug source set only | do not ship |
| `DemoLibrary.kt`, `PlayerState.kt` demo clip list | not shipped | keep as prototype harness |

## 3. Sequencing (behaviour-preserving)

1. **P-1 — extraction only**: move the geometry/token/pure files into `app/`, no behaviour change,
   build + 335 tests must stay green.
2. **P-2 — chrome inside the existing player activity**: render the new chrome around the current
   production player; keep the existing player controls behind a feature flag until parity is
   signed off.
3. **P-3 — gestures**: route production taps through `ChromeTap` and `playerGestures`, keeping the
   old path disabled by a flag.
4. **P-4 — audio effects + PiP**: attach `AudioEnhance`, add `supportsPictureInPicture` and the PiP
   policy to the production activity, plus the PiP action receiver.
5. **P-5 — menus**: replace placeholder menu rows with the working dialogs; any row that cannot
   work in production must be removed, not left as a dead end.
6. **P-6 — background service** (deferred): move playback into a `MediaSessionService`; this is the
   one architectural change that needs its own design note and its own regression pass.

## 4. Risks and mitigations

| risk | mitigation |
|---|---|
| production player holder differs from the demo state class | P-1 keeps pure files only; P-2 introduces a thin adapter, no API change to the holder |
| the approved library/home must not shift | no file under `ui/home` or `ui/library` is touched; prototype library stays a launcher |
| monetization regression | no ad or entitlement file changes; the playback path keeps "no ads during playback" |
| 4.1 stability | all work stays on `develop/4.2`; `git diff develop/4.1 -- app/` is checked after every commit |
| PiP changes activity lifecycle | PiP policy is pure + unit tested; activity changes are additive (`onUserLeaveHint`, `onPictureInPictureModeChanged`) |

## 5. Acceptance for integration

- 335 production tests plus the 18 prototype tests green.
- PiP, Sound Boost, Equalizer, subtitle style and video information available in the production
  player, with the same verified behaviour.
- Every visible menu row performs a real task; unsupported rows carry an explanation.
- No change to home/library visuals; monetization untouched.
