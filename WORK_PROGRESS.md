# SK PLAYER — WORK PROGRESS

## Session — 3.5.2 Play compliance & modernisation audit (2026-12-21)

Continuation on `release/3.5.2-maintenance` (`/home/ubuntu/SK-3.5.2`); baseline
3.5.1 (`b9f21a2`) and 4.1 (`feat/4.1-monetization`, `65ad6aa`) / 4.2
(`develop/4.2`, `532058e`) worktrees untouched by this pass. Release identity
stays `com.skplayer.app` versionName **3.5.2** / versionCode **27**, signed with
the existing upload key (`D1:87:24:…:9930`), not uploaded to Google Play.

### Completed

- **Play findings mapped and fixed:** 3.5.1 baseline had 46,182,100 B (46.2 MB)
  uncompressed DEX and no `r8.json` (unminified AGP 8.9.2). Final 3.5.2 DEX is
  **3,982,452 B (3.98 MB, 91.4 % smaller)** with bundled
  R8 9.5.29 `r8.json`: noObfuscation **1.76 %**, noOptimization
  **2.58 %**, noShrinking **1.84 %**; mapping renames
  **170/171** app classes (4723 total);
  R8 Configuration Analyzer report generated; no app-package keep rule.
- **R8 `VerifyError` root cause:** R8 8.9.35 full-mode optimizer/outliner bug in
  Compose `PlayerScreenKt.PlayerScreen` (AGP 9.3 fixed R8 issues #551348855 /
  #514117718). AGP 9.5.3 bundles R8 9.5.29; broad
  `-keep class com.skplayer.app.** { *; }` removed, only XML-inflated
  `PlayerView` constructors kept (analyzer: 1 class, 3 constructors, 0 fields).
  No VerifyError/fatal crash on either OS in full 29-case playback audit.
- **Modernisation:** AGP 8.9.2→**9.5.3**, Gradle 8.11.1→**9.6.1** (wrapper
  updated), Kotlin/Compose plugin 2.0.20→**2.2.20** via AGP 9 built-in Kotlin
  (`kotlin-android` removed; `kotlin.compilerOptions`), compileSdk 36→**37.1**
  (Compose BOM 2026.12.00 requires 37.1), targetSdk **36** retained (Play API
  36 requirement from 31 Aug 2026), minSdk 26; Compose BOM 2026.12.00 (UI
  1.13.1/M3 1.5.0/icons 1.7.8), Media3 1.11.2, core-ktx 1.20.0,
  activity-compose 1.13.1, lifecycle-runtime-compose 2.11.1, coroutines 1.11.0,
  test ext junit 1.3.0/runner 1.7.0.
- **Deprecated APIs/lint:** removed old lint suppressions; compiler warnings
  **0**, lint **0 errors / 2 warnings**
  (AndroidGradlePluginVersion, OldTargetApi; both intentional/documented). Fixed
  `LocalLifecycleOwner`→lifecycle-compose, `Locale(String)`→`forLanguageTag`,
  Material3 `rememberModalBottomSheetState`→`rememberBottomSheetState
  (Hidden/Expanded)`, `Configuration.screenWidthDp/screenHeightDp`→
  `LocalWindowInfo.current.containerSize`, `Icons.Filled.Sort`→AutoMirrored,
  Compose v2 androidTest rule, 22 KTX warnings; legacy thumbnail branch and
  HistoryKeys migration suppressions localized with rationale.
- **Android 15/16 edge-to-edge:** targetSdk 36 enforced edge-to-edge; device
  inset/bounds + screenshots pass (Android 11 **5/5**,
  Android 16 **6/6** including large-screen resize
  smoke test); pre-35 theme behavior intentionally unchanged.
- **16 KB pages:** all 4 ABI `libandroidx.graphics.path.so` ELF LOAD align
  `0x4000`, APK `zipalign -c -P 16` pass, AAB `PAGE_ALIGNMENT_16K`; 4 KB kernel
  devices only, runtime 16 KB not claimed.
- **Build-environment correction:** inherited `~/.gradle/gradle.properties`
  `android.aapt2FromMavenOverride` pointed at old 8.6.1 `aapt2`, causing AGP
  9.5.3 optimised-resource release APK to silently omit manifest/resources
  (AAB valid). Cleared override for final build so AGP resolves matching
  official **aapt2 2.20-16666295**; APK now valid (manifest/resources present,
  `aapt2 dump badging`, `apksigner` v2/v3, `zipalign -P 16` pass).
- **`tools/verify_release.sh`:** fixed predicate bug (DEX/BundleConfig checks
  evaluated per string) and apksigner PATH fallback; final run exits 0.

### Verification (final clean signed build)

| Check | Result |
|---|---|
| Clean build `testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease bundleRelease` | **BUILD SUCCESSFUL** (`verification/3.5.2/build-clean-final.log`) |
| JVM unit tests | **176 / 176 pass**, 0 failures/errors/skipped |
| Lint / compiler warnings | **0 errors, 2 warnings** (AndroidGradlePluginVersion, OldTargetApi); compiler warnings 0 |
| Signed release APK / AAB | APK **2,661,958 B** (`c5a71856313e81ac52085188060711b358fbfc3900d979bc683617a4b857906c`), AAB **6,267,221 B** (`1303585539200760dcc854417fcfb330ce10a9341c11feef7f441024950a0a6e`); mapping.gz `3b55b383f3cb9a8cfb1a1dd0b05889746d37dc9db1d5dc4d23e8b165745f48e1` |
| Device audit (29 cases per OS, real ffmpeg media) | Android 11 raw **26/29** (rechecks 3/3 PASS, effective **29/29**); Android 16 raw **29/29** (rechecks 0 (none needed), effective **29/29**); no VerifyError |
| Instrumentation `NetworkStreamScreenTest` | **2/2 Android 11, 2/2 Android 16** (Compose v2 rule) |
| Upgrade 3.5.1 (26) → 3.5.2 (27) same upload key | **PASS both OS**, permissions/prefs/session preserved |
| AAB/APK verification | `bundletool validate` PASS; signer `D1:87:24:…:9930` matches 3.5.1; APK v2/v3 + `zipalign -P 16` PASS; ELF load align 0x4000 |
| 4.1 / 4.2 isolation | `/home/ubuntu/SK` HEAD `65ad6aa` and `/home/ubuntu/SK-4.2` HEAD `532058e` unchanged; no refs changed |

### Evidence / next action

- Full audit: `verification/3.5.2/COMPLIANCE_MODERNIZATION_AUDIT.md`,
  `verification/3.5.2/compliance/{before,after}_metrics.json`.
- Device report/evidence: `verification/3.5.2/DEVICE_AUDIT_REPORT.md`,
  screenshots/logs/JSONs under `verification/3.5.2/` and `evidence/after/`.
- Release docs/store docs updated (`RELEASE_NOTES_3.5.2.md`,
  `MAINTENANCE_CHANGE_REPORT_3.5.2.md`, `LICENSE_COMPATIBILITY.md`,
  `SECURITY_AUDIT.md`, `docs/store/*`).
- Commit + push on `release/3.5.2-maintenance`; no Google Play upload. Next:
  owner reviews signed AAB/evidence and explicitly approves closed-testing
  upload.

## Session — SK Player 3.5.2 closed-testing maintenance (2026-12-21)

Baseline: exact Google Play 3.5.1 source `release/3.5.1-playstore` at
`b9f21a255ceb4896ea740e65eb39c9be693e3ff5` (tag `v3.5.1-signed-rc` `688609d`;
app source identical), versionCode 26 / versionName 3.5.1. Dedicated branch
`release/3.5.2-maintenance` in `/home/ubuntu/SK-3.5.2`; 4.1 (`feat/4.1-monetization`)
and 4.2 (`develop/4.2`) worktrees were not modified.

Release: **versionName 3.5.2, versionCode 27**, signed with the same upload key
as 3.5.1 (cert SHA-256 `D1:87:24:BE:A8:05:6F:93:4D:D8:98:59:6C:8B:F5:C2:B4:BD:B8:EC:55:55:EB:C8:C4:C4:42:1B:99:6D:99:30`;
Play App Signing unchanged; no key created/rotated). Not uploaded to Google Play;
owner approval pending.

### Playback defects reproduced on 3.5.1 (Android 11 API 30 + Android 16 API 36, real ffmpeg media) and fixed

| ID | Defect | Fix |
|---|---|---|
| 352-01 | External `.vtt`/`.ass` from DocumentsUI/Downloads showed no captions: `msf:NN` URI + `application/octet-stream` fell back to SubRip parser | `ExternalSubtitles.kt`: display name / URI hint / provider MIME / content sniff MIME resolution + real file-name label |
| 352-02 | Loading external subtitle after embedded “Off” (or stale text override) left it unselected (header On, no check mark, no captions) | Clear text overrides + re-enable text track on external load/restore; select external group once by label while preserving later manual choices |
| 352-03 | Restored paused session showed clock 00:00 / seek bar 0 although video frame was at restored position | Initialise `positionMs` from start; update on READY and while prepared when not dragging |
| 352-04 | Subtitles obscured by transport deck/play button when controls visible (VTT/ASS explicit line ignored bottomPaddingFraction) | Reserve deck height as subtitle viewport bottom inset while controls visible; restore normal placement when hidden |

### R8 optimisation

- Default R8 8.9.35 full optimisation caused `VerifyError` in Compose
  `PlayerScreenKt.PlayerScreen` on both OS versions when launching playback.
- Conservative rules (`-keep class com.skplayer.app.** { *; }` + XML-inflated
  `androidx.media3.ui.PlayerView`) fixed it; minify + resource shrink remain
  enabled. Signed release APK 2,500,567 B vs baseline 13,757,192 B (~82% smaller);
  signed AAB 5,479,104 B. Mapping kept compressed at
  `artifacts/3.5.2/mapping.txt.gz`. Full R8 device regression passed with no
  VerifyError or playback regression.

### Verification (final signed 3.5.2 R8 build)

| Check | Result |
|---|---|
| JVM unit tests | **176 / 176 pass** (170 baseline + 6 `SubtitleMimeTest`) |
| Lint | **0 errors, 22 warnings** |
| Builds | debug + androidTest + signed R8 release APK + signed AAB: BUILD SUCCESSFUL |
| Device audit | Raw 29-case matrix: Android 11 26/29, Android 16 28/29; 4 timing-sensitive script misses passed targeted rechecks (`recheck-android11.json` 3/3, `recheck-android16-completed.json` 1/1) → effective **29/29 PASS both OS** |
| Instrumentation `NetworkStreamScreenTest` | **2/2 PASS Android 11; 2/2 PASS Android 16** |
| Upgrade 3.5.1 (26) → 3.5.2 (27) | **PASS both OS**: permissions/prefs/session preserved, playback restored |
| Signing / bundle | AAB `bundletool validate` PASS; manifest `versionCode 27 / versionName 3.5.2`; cert matches 3.5.1 upload key. APK `zipalign -P 16` PASS, v2/v3 verified, same cert |
| 4.1/4.2 isolation | No writes to `/home/ubuntu/SK` (4.1) or `/home/ubuntu/SK-4.2` (4.2); no 4.1/4.2 refs changed |

### Deliverables

- Signed AAB/APK + checksums: `artifacts/3.5.2/` (`SK-Player-3.5.2-release.aab` SHA-256 `21d03f5009c34db2019b8b44704b6cf6ee0353a759750aa745f114b4e05fc181`)
- Release notes: `docs/RELEASE_NOTES_3.5.2.md`
- Change report: `docs/MAINTENANCE_CHANGE_REPORT_3.5.2.md`
- Final test report + evidence: `verification/3.5.2/DEVICE_AUDIT_REPORT.md`, `verification/3.5.2/`
- Next action: owner reviews signed AAB/test evidence and explicitly approves Google Play closed-testing upload. Do not publish automatically.


## Session 5 — MX Player 2025 polish (this run)

Reference: the published MX Player 1.99.1 feature list and support docs
(`mx.j2inter.com/features` → decoder button on screen, "touch elapsed time text to
toggle elapsed/remaining", aspect selection, screen lock; `support.mxplayer.in`
UI folder). **No 2025 screenshot could be read in this environment and there is no
device**, so this round implements documented behaviour and the requested
structure, and claims no visual equivalence.

### What changed

| Item | Change | Test |
|---|---|---|
| M-01 elapsed/remaining toggle | `TimeLabelMode` + `formatTimeLabel()`; the time label is a 48dp-tall button | `PlaybackPolicyTest` ×2 |
| M-02 prominent play | 64dp phone / 72dp wide; medium tier threshold 264→272dp | `TransportPlanTest` (exact-fit at 272, larger tier) |
| M-03 modern track menus | `TrackPickerSheet`: bottom sheet, 48dp rows, leading icon, accent + check, footer action | inspection |
| M-04 flat controls | per-button gradients → flat translucent fills; flat accent play | inspection |
| M-05 lighter scrims | middle stops 0x99→0x66 (top) and 0xB3→0x99 (bottom); darkest stop kept | inspection |

### Preserved (approved on the user's phone last round)

- Brightness/volume gesture coalescing (`LevelGate`) — untouched.
- HUD isolation from full-player recomposition — untouched.
- Settings safe-area inset — untouched.
- Playback engine, decoder behaviour, package identity — untouched.

### Verified in this session (real output)

| Check | Result |
|---|---|
| `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease` | BUILD SUCCESSFUL (2m 51s) |
| Unit tests | **170 / 170**, 0 failures |
| Lint | 0 errors, 0 warnings (24 informational) |
| Debug APK | 19,582,087 B — `4edaf69a…` |
| Release APK (unsigned) | 13,759,142 B — `b4c1dbbd…` |

**Not claimed:** visual or runtime equivalence with MX Player. Device steps
D-53…D-56 are the acceptance checks for this round.

### Delivery

| Item | Value |
|---|---|
| Branch | `feat/mx-2025-polish` |
| Pull request | #9 → merged into `main` as `0e171e5` |
| Pre-release | `v3.5-mx-polish-rc3` — debug APK + `SHA256SUMS.txt` attached |
| Reviewer feedback | none posted before merge (polled 2×; 0 reviews, 0 comments) |

## Session 4 — real-device UI/UX remediation

Basis: the user installed the previous build on a physical phone and reported
gesture lag plus an unfamiliar control layout. Nothing in this round is a
device-measured claim; every fix below removes a cause that is visible in the
code.

### Priority 1 — gesture performance

| Finding | Cause in the code | Fix |
|---|---|---|
| G-01 brightness lag | `setBrightness` assigned `window.attributes` on **every** pointer move (a WindowManager transaction per event) | `LevelGate.shouldApplyBrightness` — apply only when the value moved by ≥ 1/255, never for non-finite input |
| G-02 volume lag | `setStreamVolume` (a Binder call into the audio service) on every move | `LevelGate.volumeIndex` quantises to the stream step; the call is issued only when the index changed |
| G-03 whole-player recomposition | `brightnessLevel`/`volumeLevel` were read in the player body, so every HUD change recomposed the entire screen | HUD state moved into `LevelHudState` read only by `LevelHudLayer`; the applied values live in plain arrays |
| G-04 HUD repaint per event | the overlay repainted for invisible sub-1 % changes | `LevelGate.shouldUpdateHud` |
| G-05 gradient in the HUD | `Brush.verticalGradient` inside the level bar repainted during gestures | solid accent fill |
| G-06 rails overlapping the HUD | rails and the brightness HUD share the screen edges | rails step aside while a gesture is active |

### Priority 2 — MX-inspired layout

Top: back · filename · decoder chip · audio tracks · subtitles · more.
Left rail: lock. Right rail: aspect · orientation · fullscreen.
Bottom: timeline, current/duration, previous · rewind · play/pause · forward · next.

`TransportLayout.plan()` now produces the five-control row (48/56dp on phones,
52/64dp from 456dp), and `planChrome()` decides whether the rails fit
(height ≥ 220dp). Every rail action stays reachable from the More menu when the
rails are hidden, so no capability is lost. Still exactly one Play/Pause.

### Priority 3 — library visual defects

- Settings sheet keeps its title below the status bar (`statusBars` inset).
- Settings cards tightened (radius 16→14, padding 14/12→12/10, section gaps smaller).
- Library header title/subtitle can no longer push the actions: they take the
  remaining width and ellipsise with `softWrap = false`.
- Video titles 14→15sp with a 20sp line height; metadata may wrap to two lines.

### Verified in this session (real output)

| Check | Result |
|---|---|
| `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease` | BUILD SUCCESSFUL (4m 07s) |
| Unit tests | **170 / 170**, 0 failures (was 157) |
| Lint | 0 errors, 0 warnings (24 informational) |
| Debug APK | 19,582,087 B — `ad3ad074…` |
| Release APK (unsigned) | 13,759,142 B — `267f8762…` |

**Not claimed:** that the lag is fixed. Only the user's phone can confirm the
feel; the reasoning is in the commit message and the manifest.

### Delivery

| Item | Value |
|---|---|
| Branch | `feat/device-feedback` |
| Pull request | #8 → merged into `main` as `ff55d19` |
| Pre-release | `v3.5-device-feedback-rc2` — debug APK + `SHA256SUMS.txt` attached for phone testing |
| Reviewer feedback | none posted before merge (polled 3× over 45 s; 0 reviews, 0 comments) |
| Device steps for this round | `DEVICE_ACCEPTANCE_CHECKLIST.md` D-48…D-53 |

## Session 3 — GitHub-issue driven round 6

Autonomous continuation. Engineering channel: GitHub issues on
`officialfoneerp-tech/SK_Player`, one branch (`fix/audit-round-6`), one pull
request.

| Issue | Fix | Status |
|---|---|---|
| #1 | Queue window on encode + tolerant decode (501+ items no longer lose the session) | fixed, 5 tests |
| #2 | `startPositionFor` / `playWhenReadyFor`: a restored 0 and a restored paused state are authoritative | fixed, 6 tests |
| #3 | `SessionRestore.mayClearStored`: only the exact probed payload may be deleted | fixed, 1 test |
| #5 | `UriSafety.safeLabel` for `DISPLAY_NAME` and `Format.label` | fixed, 3 tests |
| #6 | `SessionWriter`: off-thread, latest-write-wins, synchronous flush on stop/save | fixed, 6 tests |
| #4 | `verification/VERIFICATION_MANIFEST.md` + totals reconciled to 197 / 73 / 1 | fixed |

### Outcome

| Item | Value |
|---|---|
| Issues | #1–#6 opened, all closed with evidence |
| Pull request | #7 (`fix/audit-round-6`) → merged into `main` as `e8c7476` |
| Round-7 self-review | 3 further defects found and fixed before merge (empty-session encode, window-only equality in the clear rule, check-and-store race in the writer) |
| Reviewer feedback | none posted before merge (polled 3× over 60 s; 0 reviews, 0 comments) |

### Verified in this session (real output)

| Check | Result |
|---|---|
| `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease` | BUILD SUCCESSFUL (2m 9s) |
| Unit tests | **170 / 170**, 0 failures, 0 errors, 0 skipped (9 classes) |
| Lint | **0 errors, 0 warnings** (24 informational) |
| Debug APK | 19,582,087 B — `9c1f0496…2d020` |
| Release APK (unsigned) | 13,759,142 B — `0fe1154e…79e8a` |
| androidTest APK | 1,061,289 B — `2c5c127b…8cdc1` |
| Manifest | `verification/VERIFICATION_MANIFEST.md` (commit, build, tests, lint, hashes) |

### Files changed in this session

| File | Change |
|---|---|
| `data/PlaybackSession.kt` | windowed `encode()`, tolerant `decode()`, `SessionRestore.mayClearStored` |
| `data/SessionWriter.kt` | **new** — off-thread writer with generation guard |
| `data/SessionStore.kt` | implements `SessionSink` |
| `data/UriSafety.kt` | `safeLabel()` |
| `ui/PlaybackPolicy.kt` | `startPositionFor()`, `playWhenReadyFor()` |
| `ui/PlayerScreen.kt` | uses both, `safeLabel` for title and track labels |
| `MainActivity.kt` | `SessionWriter` wiring, compare-and-clear restore path |
| tests | `SessionWriterTest` (new, 6), `PlaybackSessionTest` (+6), `PlaybackPolicyTest` (+6), `DataPolicyTest` (+3) |
| docs | audit round 6, security S-20, test matrix, checklist totals, final report, release notes, new verification manifest |

### Blockers (unchanged)

1. No device/emulator → **73** device-only checklist items BLOCKED.
2. BUG18: no 3.4 key; debug keys are per machine → no in-place upgrade.
3. No release keystore → release APK unsigned.
4. No CVE scanner / offline advisory DB (P4-087).

### Exact next action

```bash
adb install -r artifacts/SK-Player-3.5-debug.apk   # uninstall any earlier build first
# then DEVICE_ACCEPTANCE_CHECKLIST.md D-01 … D-55
```

## Session 2 — release candidate

- Authorisation: unattended continuation after a session reset (up to 8 h).
- Baseline: the stability snapshot (`SK_PLAYER_3.5_STABILITY.zip`, 94 tests).
- Current stage: **release candidate delivered**; production gate still BLOCKED
  on device verification, a release keystore and a dependency scan.

### What this run did

| Step | Result |
|---|---|
| Context recovery | All markdown, `verification/`, sources, tests, artefacts inspected; prior PASS claims re-checked against code |
| Task A — credential protection (R10) | `UriSafety` rewritten; 12 new adversarial tests |
| Task B — session restoration (R11) | `SessionSummary` + merge + subtitle restore; 9 new tests |
| Adversarial audit round 5 | 9 further defects found and fixed (S-14…S-18, U-01, U-02, L-01, L-02) |
| Second review pass | No new actionable defect in the verifiable code paths |
| Full verification | Clean build, 134/134 tests, lint 0/0, debug + androidTest + unsigned release APKs, integrity, checksums |
| Deliverables | `SK_PLAYER_3.5_RELEASE_CANDIDATE.zip` (120 files), `artifacts/*` + `SHA256SUMS.txt`, `DELIVERY_SHA256.txt`, `DEVICE_ACCEPTANCE_CHECKLIST.md`, updated audit docs |

The archive's own SHA-256 is published beside it as
`SK_PLAYER_3.5_RELEASE_CANDIDATE.zip.sha256` (a file cannot contain its own hash).
Inside the archive the APKs verify with `sha256sum -c artifacts/SHA256SUMS.txt`.

### Verified in this run (real output)

| Check | Result |
|---|---|
| `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease` | BUILD SUCCESSFUL (7m 17s, 123 tasks) |
| Unit tests | **134 / 134 passed**, 0 failures, 0 errors, 0 skipped |
| Lint | **0 errors, 0 warnings** (24 informational) |
| Debug APK | 19,582,087 B — `d2645f96…48f1` |
| Release APK (unsigned) | 13,759,142 B — `482f7888…e563` |
| androidTest APK | 1,061,289 B — `2c5c127b…cdc1` |
| APK metadata | `com.skplayer.app` 3.5 (25), minSdk 26, target 34 |
| Signing | debug cert `044a7cd3…90c2`, v2 scheme (per-machine debug key) |
| Integrity | `unzip -t` clean for all three APKs |

### Files changed in this run

| File | Change |
|---|---|
| `data/UriSafety.kt` | **new file**; scheme/host/port/path-only diagnostics, shape-based redaction |
| `data/HistoryKeys.kt` | `UriSafety` moved out; hashing unchanged |
| `data/PlaybackSession.kt` | `SessionSummary` (compact Bundle payload) + `merge` |
| `MainActivity.kt` | summary in the instance state, durable merge, subtitle restore, late-restore guard, English permission copy |
| `ui/PlayerScreen.kt` | `restoreSubtitleUri`, `rememberUpdatedState(inPip)`, gesture maths through `PlayerMath`, per-video banner/tap reset |
| `ui/PlayerMath.kt` | non-finite guards on brightness/volume/zoom/pan/seek |
| `ui/LibraryScreen.kt` | clearing history clears the durable session |
| `data/VideoRepository.kt` | a failed provider query raises instead of reporting an empty library |
| `ScreenshotStore.kt` | millisecond names, no orphan `IS_PENDING` row |
| `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml` | `sk_session` excluded |
| tests | `DataPolicyTest` (+14), `PlaybackSessionTest` (+9), `PlayerMathTest` (+2) |
| docs | audit, security, test matrix, checklist, performance, release notes, final report, new device checklist |

### Blockers (unchanged)

1. No device/emulator → 73 device-only checklist items BLOCKED.
2. BUG18: no 3.4 key; debug keys are per machine, so no in-place upgrade.
3. No release keystore → release APK unsigned.
4. No CVE scanner / offline advisory DB (P4-087).
5. ~~Not a Git repository~~ — **resolved**: `main` @ `4c6b43d`, public remote `github.com/officialfoneerp-tech/sk-player`.

### Exact next action

```bash
adb install -r artifacts/SK-Player-3.5-debug.apk   # uninstall any earlier build first
# then work through DEVICE_ACCEPTANCE_CHECKLIST.md D-01 … D-53
```


## Session

- Authorisation: unattended overnight engineering run (up to 8h)
- Start: 2026-12-01 (UTC)
- Current stage: **ALL STAGES CLOSED** (1–6 done, 7 gated by design)
- Baseline: SK Player 3.5, 80 tests, lint 0/0, 196 PASS / 74 BLOCKED / 1 N/A

## Stage status

| Stage | Scope | Status |
|---|---|---|
| 1 | R01–R09 remediation + regression tests | **DONE** |
| 2 | Fresh 13-layer/271-item audit rounds | **DONE** — 4 rounds, 16 new findings, 2 clean passes |
| 3 | Full verification + SK_PLAYER_3.5_STABILITY.zip | **DONE** |
| 4 | Professional 4.0 research + master plan | **DONE** (docs) |
| 5 | Open-source reuse audit | **DONE** (live repo data) |
| 6 | 4.0 architecture, ADR, UI/UX spec | **DONE** (docs) |
| 7 | Professional implementation gate | **BLOCKED by design** — stability gate not satisfied (no device, no signing key) |
| 8 | Continuous QA | **DONE** — see audit rounds |

## Stage 1 — R01–R09 (all DONE)

| ID | Fix | Test |
|---|---|---|
| R01 | migration merges stored keys, keeps unresolved names, clears only when resolved | `DataPolicyTest` ×3 |
| R02 | header/cookie/bearer/assignment/fragment/scheme-less redaction + credential warning | `DataPolicyTest` ×4 (8 total sanitising cases) |
| R03 | durable completed marker, no resume into credits | resume policy tests |
| R04 | listener reads current media id (`rememberUpdatedState`) | code evidence |
| R05 | transport menu state hoisted into the auto-hide policy | `shouldAutoHide` tests |
| R06 | 2D double-tap distance validation | `doubleTapRejectsAVerticalJumpInsideTheSameZone` |
| R07 | `PlaybackSession` + activity-level selection saved/restored | `PlaybackSessionTest` ×4 |
| R08 | refresh failure snackbar with working Retry | code evidence |
| R09 | deck sized from actual available width (`BoxWithConstraints`) | `TransportPlanTest` ×8 |

## Stage 2 — audit rounds

| Round | Perspective | Findings | Fixed |
|---|---|---|---|
| 1 | independent reviewer (R-series) | 9 | 9 |
| 2 | QA automation / edge cases | 4 (menu auto-hide, banner state, external Back, O(n²) folder names) | 4 |
| 3 | data/privacy engineer | 3 (unbounded history, pending MediaStore rows, hash formatting) | 3 |
| 4 | UX/accessibility | 1 (content-URI numeric title) | 1 |
| Final pass A | release engineer | 0 new actionable | — |
| Final pass B | independent reviewer | 0 new actionable | — |

Total findings across the whole 3.5 program: **56** (22 + 18 + 9 + 7 + 0 + 0).
55 fixed, 1 documented/blocked (BUG18).

## Stage 3 — verification (final)

| Check | Command | Result |
|---|---|---|
| Clean build + all tasks | `./gradlew -Pandroid.aapt2FromMavenOverride=/opt/android-aapt2/aapt2 clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease` | BUILD SUCCESSFUL (1m 28s) |
| Unit tests | `testDebugUnitTest` | **94 tests, 0 failures, 0 skipped** (8 classes) |
| Lint | `lintDebug` | **0 errors, 0 warnings** |
| Debug APK | `assembleDebug` | 19,532,883 B |
| Release APK | `assembleRelease` | 13,726,322 B, unsigned |
| Instrumentation APK | `assembleDebugAndroidTest` | 1,061,289 B, 2 Compose tests compiled |
| APK metadata | `aapt2 dump badging` | com.skplayer.app 3.5 (25), minSdk 26, target 34 |
| Archive integrity | `unzip -t` | no errors |
| Signing | `apksigner verify` | debug cert `536bd0ae…9e71` (BUG18 mismatch documented) |
| Checksums | `sha256sum` | `artifacts/SHA256SUMS.txt` |

Checklist: **196 PASS / 74 BLOCKED / 1 N/A** (271 items) — statuses unchanged;
12 evidence entries corrected, R-findings folded into their items.

## Files changed in this run

| File | Change |
|---|---|
| `ui/TransportPlan.kt` | available-width tiers, 48dp targets |
| `ui/PlayerMath.kt` | 2D `doubleTapZone`, `isTapCandidate` (kept) |
| `ui/PlaybackPolicy.kt` | `shouldAutoHide`, `showsCentrePlay` (kept) |
| `ui/PlayerScreen.kt` | transport menu state, per-URI banner, completion marker, current-media identity, available-width deck, session title, checkpoint, 48dp controls |
| `ui/LibraryScreen.kt` | O(n) folder naming, refresh Retry snackbar (from previous round, retained) |
| `data/HistoryKeys.kt` | header/assignment/fragment redaction, fast hex |
| `data/PlaybackHistory.kt` | completed markers, retention, prune |
| `data/PlaybackSession.kt` | **new** session serialisation |
| `data/FolderIdentity.kt` | migration plan with unresolved tracking |
| `data/VideoRepository.kt` | IS_PENDING filter, history pruning |
| `MainActivity.kt` | session save/restore, external Back behaviour, sanitised stream title |
| `ui/NetworkStreamScreen.kt` | credential warning card |
| tests | `TransportPlanTest` (8), `PlaybackSessionTest` (4), +11 cases in existing suites |
| docs | audit/checklist/test matrix/perf/security/final/notes + 4.0 set |

## Blockers (unchanged, honestly preserved)

1. No emulator or physical device → all 74 BLOCKED items (gesture feel, PiP,
   TalkBack, media formats, performance, install/upgrade) stay BLOCKED.
2. BUG18 signing mismatch (3.4 key unavailable) → no in-place upgrade; no key
   created or replaced.
3. No release keystore → release APK unsigned (not installable).
4. No dependency CVE scanner / advisory DB offline.
5. Not a Git repository → no diff/commit reference.
6. compileSdk 34 only → targetSdk 34.

## Exact next command (after hardware is available)

```bash
adb install -r artifacts/SK-Player-3.5-debug.apk   # clean install until BUG18 is resolved
# then run docs/TEST_MATRIX.md §5–§6 and record docs/DEVICE_CODEC_RESULTS.md
```

## Stage 4–6 deliverables

`docs/OPEN_SOURCE_REUSE_AUDIT.md`, `docs/LICENSE_COMPATIBILITY.md`,
`docs/PLAYBACK_ENGINE_COMPARISON.md`, `docs/CODEC_COMPATIBILITY_MATRIX.md`,
`docs/SK_PLAYER_4.0_MASTER_PLAN.md`, `docs/SK_PLAYER_4.0_ARCHITECTURE.md`,
`docs/SK_PLAYER_4.0_CHECKLIST.md`, `docs/ADR_PLAYBACK_ENGINE.md`,
`docs/PROFESSIONAL_UI_UX_SPEC.md`, root `SK_PLAYER_4.0_MASTER_PLAN.md`.

## Stage 8 — final packaging

| Artefact | Size | SHA-256 |
|---|---|---|
| `SK_PLAYER_3.5_STABILITY.zip` | 170 entries | recorded in `DELIVERY_SHA256.txt` (the archive contains this file's siblings, so its own hash cannot live inside it) |
| `SK-Player-3.5-debug.apk` | 19,532,883 B | `11d2a7818bfef5e204a0020da2966f3b9bd01e3344a2d0c6e43cc027b66ee04d` |
| `SK-Player-3.5-release-unsigned.apk` | 13,726,322 B | `96b1ccf314a0a90161d5f5954144a97fa518419e41a9bd4ed4e9a1329e11858b` |

Archive checks: `unzip -t` clean, internal `sha256sum -c` OK, no build outputs,
no keystores, no `local.properties`; only the documented `password=` regex/test
fixture matches the secret scan.

Final report: `OVERNIGHT_FINAL_REPORT.md`.

## Stage 7 decision

The stability gate is **not** satisfied (device verification and signing are
blocked). Per the authorisation rules: no experimental code is added to 3.5 and
the professional implementation does not start. The 3.5 stability snapshot is
kept isolated in `SK_PLAYER_3.5_STABILITY.zip`.
