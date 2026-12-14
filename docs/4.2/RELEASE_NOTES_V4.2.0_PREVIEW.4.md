# SK Player 4.2 — `v4.2.0-preview.4`

The first 4.2 build where the approved playback interface runs **inside the real app** on the
shipped Media3 1.4.1 stack, audited, fixed and re-audited.

* branch `develop/4.2`, commit `37d4078`
* application id **`com.skplayer.app.preview`** — installs beside the shipped app, never replaces it
* APK `sk-player-4.2-preview.4.apk`, 25,792,171 B,
  SHA-256 `94cee1f6a7ff92e3a252daab39da6e79ccf59abd435ff04324974b77dc34bd05`

## What is new in this build

| area | state |
|---|---|
| integrated player (`ui/player4`) on the production engine | **working** — decoder read-back `OMX.google.h264.decoder · software`, one `ExoPlayer`, no second decoder stack |
| background audio | **working** — the shipped `PlaybackEngineHolder` owns the engine when enabled; position advanced 17 546 → 31 657 ms while on the launcher |
| system media notification | **not delivered in this preview** — starting the foreground service from this screen tripped Android's `startForeground` deadline, so it is not started; stated, not faked |
| resume / history | **working** — per-clip positions, 5 s minimum, 5 s end guard, 20 entries |
| subtitle timing and A/V sync | **working** — ±30 s / ±5 s through the production `SyncAwareRenderersFactory`, persisted per clip |
| Sound Boost + equalizer | **working** — real `LoudnessEnhancer`/`Equalizer`, read back (`boostDb=4.0 readBack=4.0 session=1737`) |
| A-B repeat | **working** — a real Set A / Set B / Clear dialog over the loop the ticker enforces |
| decoder preference | **partial** — reorders decoder selection for the rebuilt engine; mid-playback switching is not exposed by Media3 1.4.1 |
| landscape controls and gestures | **working** — 7/8 named-node checks; the one failure is adb's inability to inject a double tap, covered by a unit test |
| PiP | **working** — `mode=pinned`, action glyph now matches the action, chrome stands down |
| settings | **working** — auto-hide, seek step, keep-screen-on, orientation, background audio, resume, decoder preference all persist and apply |

## Audit trail in this release

Three independent audit rounds ran against this code and every confirmed finding was fixed and
re-checked: round 4 (1 critical, 2 high, 7 medium, 7 low), round 5 (2 high, 7 medium, 8 low),
round 6 (3 high, 3 medium, 8 low). The critical one is worth naming: **background audio had never
worked** in the integrated screen, because the service was never started, `ON_STOP` paused a
process-owned engine, and the next destroy released it.

Reports: `docs/4.2/audit/round-4-glm.md`, `round-5-glm.md`, `round-6-glm.md`.
Fixes with the exact verification for each: `docs/4.2/AUDIT_FIX_HISTORY.md`.
Model attribution is stated as the reports themselves name it; rounds 2 and 3 failed with no
report and are recorded as failures.

## Gates

| gate | result |
|---|---|
| production unit tests (`:app:testDebugUnitTest --rerun-tasks`) | **345 / 345** |
| integration policy tests (`IntegrationPolicyTest`) | 10 / 10 inside that suite |
| portrait hit test (`harness/p4_hit_test.sh`) | **14 / 14** |
| landscape toolbar (`harness/p4_land_toolbar.sh`) | **7 / 8** (double-tap injection limitation) |
| stability (10 seeks, 2 landscape round trips) | 0 crashes, 0 ANRs, PSS 185 → 193 MB |
| `app/` diff vs `develop/4.1` | non-zero by design (sanctioned integration); production suite untouched |

## Not verified (blocked, not passed)

Physical-device behaviour: sensor rotation, thermal, Doze, HDR, Bluetooth/headphone routing,
TalkBack speech, 120 Hz touch latency, real double-tap injection, and the media notification.

## Install

```
adb install sk-player-4.2-preview.4.apk
adb shell am start -n com.skplayer.app.preview/com.skplayer.app.ui.player4.Player4Activity
```
