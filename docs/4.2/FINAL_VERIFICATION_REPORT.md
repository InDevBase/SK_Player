# Final verification report — SK Player 4.2 landscape round

Baseline `9050ca1` → this round `552fefb` (release `v4.2.0-preview.1`).
Branch `develop/4.2`. Production code untouched: `git diff develop/4.1 -- app/` = **0 files**.
No merge to `main`, no Play Store publication, 4.1 and monetization work untouched.

## 1. What was verified, and how

| check | command / method | result |
|---|---|---|
| Prototype build | `./gradlew :playerdemo:assembleDebug` | **BUILD SUCCESSFUL**, APK 24,587,272 B |
| Production regression | `./gradlew :app:testDebugUnitTest --rerun-tasks` | **25 suites · 335 tests · 0 failures · 0 errors · 0 skipped** |
| Geometry audit, portrait | `harness/apk_audit.py --only portrait` | **29 / 29**, P0/P1/P2/P3 = 0 |
| Geometry audit, landscape | `harness/apk_audit.py --only landscape --trees land/sk3/trees` | **13 / 13**, P0/P1/P2/P3 = 0 |
| Touch suite | `harness/apk_hit_test.sh` | **12 / 12 PASS** |
| Release assets | HTTPS download of each asset, size + SHA-256 | **4 / 4 verified** |
| PDFs | header, page count, image count, `%%EOF` | **4 / 4 verified** |
| Evidence tree | capture counts per folder | 17 MX · 15 before · 19 + 19 after · 44 portrait · 63 MX hierarchy |

Test methods: every touch assertion reads the player state back over the debug channel
(`SKSTATE`) and compares before/after, so a stale frame cannot fake a pass; geometry comes
from `uiautomator` bounds compared with the MX dump; HUD presence is measured as a
grey-level delta between the same slot with and without the HUD.

## 2. Previously fixed defects — retested

| defect | retest | status |
|---|---|---|
| Library → player re-entry lost touch | Back → library → tap first row → tap play toggles | **PASS** (`reentry-play-toggle`) |
| Eight failed touch tests from the 9d04d8a round | full suite re-run on the new build | **12 / 12 PASS** (the eight cases are all covered, plus four new ones) |
| Stale gesture lambdas (chrome flag read from the first composition) | tap resolution after chrome toggles, incl. opt-in seek pair | **PASS** |
| Frozen position clock while paused | seek while paused updates the clock; seek-by computes from it | **PASS** (`seek-forward` 8000 → 18000) |
| Subtitle parking in the middle (0.6 clamp) | `pad=0.33`, bottom 723 px | **PASS** |

## 3. Functional coverage

Playback functions exercised on the current build: play/pause, seek by tap and by button,
seek preview, ±10 s (opt-in in landscape, default in portrait), lock and unlock, chrome
show/hide and auto-hide, drawer (root and six sections), aspect ratio dialog, video zoom
dialog and zoom state, audio-track list and selection, subtitle list/selection and panel,
speed dialog, sleep timer, properties, settings, A-B repeat, loop, shuffle, double-tap
seek, hold-2×, pan while zoomed, portrait ⇄ landscape re-layout, and library navigation.

## 4. Visual quality

Judged structurally, not by eye (`look_at_image` is unavailable here — HTTP 403):
- subtitle box bottom 723 px = reference line; side inset 36 dp
- drawer six rows at 63–819 px, 10 px from the right edge, 196 dp wide
- toolbar 48 dp with four 48 dp actions and a 40 dp overflow; decoder is an icon
- seek bar 141–1779; timestamps 21–141 and 1779–1899
- transport lock 24–173 · prev 556–825 · play 825–1094 · next 1094–1363; play centre 959.5
- chrome fade measured at 90 / 200 / settled: 116.4 → 98.6 → 97.9 against 124.5 hidden
- HUD slots volumes 48–173 × 301–779 and brightness 1747–1872 × 301–779, both live

## 5. Emulator vs physical device

**All testing happened on an emulated Android 11 container (redroid).** That means:

| verified on emulator | **not** verified (needs hardware) |
|---|---|
| layout geometry at 420 dpi, both orientations (logical landscape) | sensor rotation, hinge/fold behaviour |
| touch routing, all 12 cases | touch latency and 120 Hz feel |
| decode + subtitle rendering + audio track switching | HDR, wide colour, refresh-rate switching |
| chrome animation timing at 60 fps capture | doze, PiP, background playback limits |
| 335 unit tests of the production module | TalkBack speech and switch access |

## 6. Remaining limitations

1. **3.8 dp residual** on the audio/overflow boundary (audio ends 1805 vs 1815).
2. **Drawer differs by one row between orientations** (portrait keeps “Select subtitle”); intentional.
3. **MX brightness/volume HUD still unobservable** in this container; only its slot is measured.
4. **Pinch cannot be injected by adb**; zoom/pan verified through state and a captured frame.
5. **No physical-device pass** (see §5).
6. **Release tag is a prerelease** (`v4.2.0-preview.1`); nothing is published to Google Play.

## 7. Deliverables

- Code and evidence: commit `552fefb` on `develop/4.2`, pushed.
- Permanent assets: https://github.com/InDevBase/SK_Player/releases/tag/v4.2.0-preview.1
  (APK, MX demonstration, SK demonstration, side-by-side), each downloaded and hashed.
- Manifests and reports: `docs/4.2/EVIDENCE_MANIFEST.md`, `docs/4.2/FINAL_DESIGN_REVIEW.md`,
  `docs/4.2/SKILL_USAGE_REPORT.md`, this file.

Awaiting owner approval. No further changes were made after the verification above.
