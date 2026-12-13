# Landscape playback refinement — MX Player evidence vs the refined SK prototype

Baseline `9d04d8a` → this round. Home / media library untouched; landscape playback only.
Production application code untouched: `git diff develop/4.1 -- app/` = 0 files.

- Report: `/refinement.html` · PDF: `docs/4.2/MX_VS_SK_LANDSCAPE_REFINEMENT.pdf`
  (13 pages, MX / before / after, 1:1 with the 1920 × 1080 captures, 39 images)
- APK: `artifacts/4.2/sk-player-4.2-playback-demo-debug.apk`
  SHA-256 `8197e845bcb4485a…` · 24,585,916 bytes
- Generators: `prototype/4.2/make_refinement.py`, harnesses in
  `research/4.2-evidence/harness/` (`session_land_sk.sh`, `session_land_mx.sh`,
  `apk_hit_test.sh`, `apk_audit.py`, `apk_capture.sh`)
- Evidence: `research/4.2-evidence/land/sk` (before), `…/land/sk2` (after, 19 states),
  `…/apk` (portrait, 28 states), `…/land/mx` (reference)

## 1. The twelve recorded differences, resolved

| # | recorded difference | what changed | verification |
|---|---|---|---|
| D-1 | toolbar band | unchanged (0,63–1920,189) | audit, both rounds |
| D-2 | toolbar actions: decoder badge, audio slot ends 10 px early | decoder is now an icon in the measured 1437–1563 slot; actions are 48 dp with a 40 dp overflow, so the row ends on the screen edge | audit `decoder` + `overflow` checks pass; residual 3.8 dp on the audio/overflow boundary is recorded below |
| D-3 | seek row: bar 120–1800, timestamps flush to the edge | 8 dp side insets, 45.7 dp timestamp boxes → **bar 141–1779**, position 0–141, duration 1779–1899, tabular figures | audit `seek bar 141–1779` passes |
| D-4 | transport left cluster | unchanged: lock 24–173 · prev 556–825 · play 825–1094 · next 1094–1363 | audit passes |
| D-5 | landscape carried extra −10/+10 buttons | **hidden by default**; opt-in via Settings → Playback → “Landscape seek buttons” (debug `seekbtns:on`) | audit asserts the pair is absent; the opt-in state is captured (`L04` with pair, `L01` without) |
| D-6 | play centre | unchanged at 959.5 px | audit passes |
| D-7 | locked chip at the left centre | moved into the transport slot: 24,831–173,954, icon centre 98 × 894 | a11y node measured at 67–130 × 863–926 (centre 98.5 × 894) |
| D-8 | drawer anchor 42 px lower than the reference | unchanged in this round (deliberate margin); recorded as remaining | — |
| D-9 | subtitle sat inside the band | reserves the space measured at layout: **padding fraction 0.35, bottom 702 px = chrome edge** (reference 723 px) | debug state `pad=0.35 subtitleLeft=378` |
| D-10 | subtitle with chrome hidden | same measured padding, drops to the bottom edge | `L09b-subtitle-hidden` |
| D-11 | brightness HUD slot | kept 47.6 × 182 dp at the right edge (1747–1872 × 301–779) | band comparison: slot mean 58.0 vs 172.6 without the HUD (Δ 114.6) |
| D-12 | volume HUD slot | kept at the left edge (48–173 × 301–779) | band comparison: 38.4 vs 75.4 (Δ 36.9) |

## 2. The owner's checklist

| item | result | evidence |
|---|---|---|
| hide unnecessary landscape seek buttons | default off, opt-in setting | `L01` tree has no Rewind/Forward node; audit check passes |
| correct the screen-lock position | chip in the transport slot | node 67–130 × 863–926, container 24–173 × 831–954 |
| seekbar geometry and timestamp padding | 141–1779 bar, 8 dp insets | a11y `Seek bar 141,702–1779,833` |
| subtitle positioning | bottom on the chrome edge | `pad=0.35`, captured in `L09`/`L09b` |
| decoder icon and overflow alignment | icon + 48/40 dp slots | audit `decoder`/`overflow` checks |
| icon sizes, strokes, spacing | primary 24 dp, toolbar 22 dp, play 26 dp, 48 dp slots | constant in `Metrics.kt`, verified by node bounds |
| overlay opacity and gradient | 20 % / 14 % / 38 % scrims (measured values) unchanged and re-checked | `Theme.kt`, gradient stops |
| typography and hierarchy | title 16 sp semibold, timestamps 12 sp tabular, secondary tint 0.92 α | `L01` capture |
| control show/hide animation | 220 ms fade confirmed mid-flight | toolbar band mean 116.4 at 90 ms → 98.6 at 200 ms → 97.9 settled (124.5 hidden) |
| brightness and volume HUDs | both render in the measured slots | band deltas 114.6 / 36.9 |
| pinch zoom and pan | zoom 1.8× + pan offset reported and captured; pinch reads live state | `L13b-zoom-pan`, `SKSTATE scale=1.8 pan=120,-80` |

## 3. Defects found and fixed while verifying

1. **Library → player re-entry.** `onOpenClip` was an empty default lambda, so the library
   row after Back did nothing; system Back also finished the activity instead of returning
   to the library. Both paths are wired (`openClip`, `exitPlayer`, `BackHandler`).
2. **Stale gesture lambdas.** `pointerInput(state.locked)` captured `chromeVisible` and the
   tap resolver once per key, so after the first composition every tap was resolved with
   stale values. Now read through `rememberUpdatedState`.
3. **Frozen clock while paused.** `snapshotFlow { exo.currentPosition }` is not a snapshot
   state, so the position only advanced during playback; seeking while paused left the time
   and any subsequent seek-by on the old value. `seekTo`/`seekBy` now update the exposed
   position, and the ticker refreshes once paused.
4. **First-touch loss.** The first touch after the system bars hide is consumed by the
   system in immersive mode; the harness primes it. This — not the app — was the cause of
   the earlier 8/8 failed touch table, together with `input tap` being unreliable here.
5. **Portrait regression check.** Portrait band geometry, the seek pair and the 10 s step
   still behave as before (`P01`…`P22` re-captured, 29/29 audit checks pass).

## 4. Verification record

| check | command | result |
|---|---|---|
| touch tests | `harness/apk_hit_test.sh` | **12 / 12 PASS** (play toggle on/off, lock, unlock, pair hidden, pair opt-in visible, seek forward, overflow, chrome toggle, back-to-library, re-entry play, portrait play) |
| geometry audit, portrait | `apk_audit.py --only portrait` | **29 / 29 pass**, P0/P1/P2/P3 = 0 |
| geometry audit, landscape | `apk_audit.py --only landscape --trees land/sk2/trees` | **13 / 13 pass**, P0/P1/P2/P3 = 0 |
| production regression | `:app:testDebugUnitTest --rerun-tasks` | see `LANDSCAPE_REFINEMENT_TESTLOG.txt` |
| production code | `git diff --name-only develop/4.1 -- app/` | 0 files |
| captures | `apk_capture.sh`, `session_land_sk.sh` | 28 portrait, 19 landscape (refined), 15 landscape (before), 15 MX reference |

## 5. Remaining, honestly

1. **Overflow/audio boundary is 3.8 dp off** (audio ends 1805 instead of 1815): the row's
   last two slots measure 4.4 dp narrower than their nominal size in this Compose version.
   Not visible at normal viewing distance, recorded rather than hidden.
2. **Subtitle sits 21 px (8 dp) above the reference position.** MX's own subtitle box
   overlaps the band by 21 px; SK stops exactly on the band edge because the padding is
   derived from the measured layout, not from a magic number.
3. **Drawer anchor (D-8) unchanged**: SK keeps an 8 dp margin from the status inset and the
   right edge; the reference anchors flush.
4. **MX brightness/volume HUD still not observable** (gesture does not fire in this
   container), so its HUD remains slot-measured only; SK's HUDs are verified by pixels.
5. **Pinch cannot be injected by adb.** Zoom/pan is verified through the state and a
   captured zoomed frame, not through a synthetic two-finger gesture.
6. Landscape is a logical display (`wm size`), not a physical rotation.
