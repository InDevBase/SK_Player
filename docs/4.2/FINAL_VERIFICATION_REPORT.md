# Final verification report — `v4.2.0-preview.2`

Branch `develop/4.2`. Production untouched: `git diff develop/4.1 -- app/` = **0 files**.
No merge to `main`, no Google Play publication, 4.1 and monetization work untouched.
Home and library screens unchanged.

## 1. Corrections implemented (from `PRIORITIZED_IMPROVEMENT_REPORT.md`)

| # | finding | fix | verification |
|---|---|---|---|
| 1 | overflow 43.8 dp, audio 44.2 dp | toolbar arithmetic extracted to `ToolbarMath.kt`; every action and the overflow are exact 48 × 48 dp targets, no overlap | hierarchy: Playlist/Decoder/Subtitle/Audio/More all **48.0 × 48.0 dp**, x 1290–1920; audit check “any toolbar target < 48 dp” passes |
| 2 | dialog claimed hardware while running software | `DecoderInfo.RecordingSelector` records the component ExoPlayer really selected; dialog and settings show name + kind | `report` → `decoder=OMX.google.h264.decoder kind=software`; dialog shows the same string |
| 3 | dialog labels 12 sp | row labels 14 sp, titles 18 sp, secondary 13 sp (tokens) | unit test `dialogTypeIsAtLeastFourteenSp`; captured `L10`/`L11` |
| 4 | scrims and panel alphas scattered as literals | `DesignTokens.kt` (`Tokens`); 9 call sites replaced | unit tests `scrimsAreOrderedAndOpaqueEnoughAtTheBottom`, `panelAlphasStayInRange` |
| 5 | interaction jank 57 % | removed duplicate position publisher, gated the ticker on visible chrome | **57.1 % → 29.1 %** janky, p50 77 → 48 ms (see `PERFORMANCE_REPORT.md`) |
| 6 | gesture/fullscreen/subtitle/seek/zoom/lock/orientation | walked all of them on the new build | 12/12 touch tests; subtitle `pad=0.33` → bottom 723 px; zoom `scale=1.8 pan=120,-80`; lock chip 98 × 894 |
| 7 | complete visual + functional audit | re-captured 19 landscape + 44 portrait states, re-ran both audits | landscape **14/14**, portrait **29/29**, P0–P3 = 0 |
| 8 | regression tests for every corrected defect | new `playerdemo` JVM suite `AuditRegressionTest.kt` | **13 tests, 0 failures**; production suite untouched at **335 tests, 0 failures** |

## 2. Test results

| suite | result |
|---|---|
| `:playerdemo:testDebugUnitTest` (new) | **13 / 13 pass** |
| `:app:testDebugUnitTest` (production, unchanged) | **25 suites · 335 tests · 0 failures · 0 errors · 0 skipped** |
| `harness/apk_hit_test.sh` | **12 / 12 PASS** |
| `apk_audit.py --only landscape` (new trees) | **14 / 14**, P0/P1/P2/P3 = 0 |
| `apk_audit.py --only portrait` | **29 / 29**, P0/P1/P2/P3 = 0 |
| Release assets | **8 / 8** downloaded, sizes exact, SHA-256 identical |

## 3. Deliberate deviations, recorded

- **D-2′ toolbar shift**: the reference keeps a 40 dp overflow (1815–1920) which is below the
  44 dp accessibility floor. SK now gives the overflow 48 dp, which moves the four actions
  **8 dp left** (1290–1794 instead of 1311–1815). Accessibility won over pixel parity; the
  alternative (48 dp hit box overlapping the audio action) left the audio button at 40 dp of
  usable width and was rejected.
- **Subtitle** stays exactly on the reference line (bottom 723 px, fraction 0.33).
- **Drawer** 6 rows, 63–819 px, 10 px from the right edge.

## 4. Emulator vs physical device — explicit gaps

Everything below was measured on an **emulated Android 11 container** (redroid).

| verified on the container | **not verified — needs hardware** |
|---|---|
| layout geometry at 420 dpi, portrait + logical landscape | sensor rotation, foldables, cutouts |
| touch routing (12 cases), target sizes | real touch latency, 120 Hz input |
| decode path, audio-track switch, subtitle render | hardware decoder names and HDR/wide-colour paths |
| frame statistics (software decode) | phone frame timing, thermal behaviour |
| zoom/pan state | pinch gesture itself (adb cannot inject two fingers) |
| 13 + 335 unit tests | TalkBack, switch access, PiP, Doze |

The performance numbers in `PERFORMANCE_REPORT.md` are container numbers; the report states which
part of the improvement is an application fix and which part cannot be judged without a phone.

## 5. Known limitations after this round

1. Landscape action cluster sits 8 dp left of the reference (D-2′, deliberate).
2. Pinch cannot be injected by adb; zoom/pan verified through state and a captured frame.
3. MX's own brightness/volume HUD remains unobservable in this container.
4. No physical-device pass (see §4).
5. Prerelease only — nothing published to Google Play.

## 6. Deliverables

- APK, landscape demo, MX-vs-SK comparison video, before/after screenshot archive, comparison PDF,
  skill usage report, this performance report and this verification report: all attached to
  `v4.2.0-preview.2` and hash-verified (see `EVIDENCE_MANIFEST.md`).
- Code: `playerdemo` (prototype) only; `app/` untouched.
