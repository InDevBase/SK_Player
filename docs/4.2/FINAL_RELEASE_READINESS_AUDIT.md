# SK Player 4.2 — Final Release Readiness Audit

Date: 2026-12-25
Branch: `develop/4.2`
Scope: final release-build readiness of the 4.2 integrated player (`com.skplayer.app`, versionCode 29,
versionName `4.2.0`) after the round-27 audit fixes (`6a9abe4`) and the release build-type patch.
No Play Store upload was performed (explicit owner instruction); no release signing key exists in
the repository (BUG18 remains an owner-blocked item).

## 1. Release build-type patch (was uncommitted at audit start)

Four files still had uncommitted release-variant fixes from the interrupted release pass. They
make the release build behave like the preview build for the approved 4.2 player:

| File | Change |
|---|---|
| `MainActivity.kt` | `isPreviewBuild` now true for `release` as well as `preview` → release opens the B2 library + 4.2 `Player4Activity`, not the legacy 4.1 screen |
| `NowPlayingBar.kt` | legacy 4.1 `NowPlayingBar` is skipped for `release` too (no duplicate notification id 1001 / stale paused queue) |
| `Player4Activity.kt` | PiP toggle action is `com.skplayer.app.PIP_TOGGLE` (production namespace, was `.preview.`); back-to-library from a task-root player also applies to `release` |
| `Player4NotificationService.kt` | notification actions use `com.skplayer.app.NOTIF_{PLAY_PAUSE,NEXT,PREVIOUS,STOP}` (were `.preview.`) |

These are the only production-code changes in this pass; the 4.2 playback/StreamBoost code from
`6a9abe4` is unchanged.

## 2. Build and unit tests

```
./gradlew :app:assembleRelease :app:assemblePreview :app:testPreviewUnitTest :app:testReleaseUnitTest
BUILD SUCCESSFUL (release + preview + both unit-test variants)
```

| Gate | Result | Evidence |
|---|---|---|
| `:app:assembleRelease` (R8 minify + resource shrink) | **PASS** — `app-release-unsigned.apk`, 7,956,744 B, SHA-256 `3670f05b5b49e4c1406689c49460a11793c9966cccdadebe8419d5dc64b81b4c`; mapping/seeds/usage generated | `research/4.2-evidence/release-cert/build-info.txt` |
| `:app:assemblePreview` | **PASS** — `app-preview.apk`, 25,976,091 B, SHA-256 `3c2f4f341e6be402d0061a68e65623441258268646f4f579898b167003a37657` | same |
| `:app:testPreviewUnitTest` | **PASS** — 401 tests, 0 failures, 0 errors, 0 skipped | same |
| `:app:testReleaseUnitTest` | **PASS** — 401 tests, 0 failures, 0 errors, 0 skipped | same |
| Release APK badging | `com.skplayer.app`, versionCode 29, versionName 4.2.0, minSdk 26, targetSdk 36 | same |
| Release signing | **UNSIGNED** by design — no release keystore in the repo (BUG18 owner-blocked); the local emulator certificate run used a debug-key-signed *copy* only as a test identity | same |

## 3. Release-bypass absence (static + runtime)

- Release `classes.dex` does **not** contain the QA entitlement pref name `sk_test_entitlement`
  (the `BuildConfig.DEBUG` branch is compiled out). Verified on the built release APK.
- `run-as com.skplayer.app id` is rejected (release is not debuggable).
- The debug broadcast `com.skplayer.app.DEBUG` with `cmd=report` produces no `SKSTATE` log line on
  the release build. (The `SKSTATE` literal exists in the shrunk bytecode because the helper is
  retained, but `registerDebugBridge` is called only under `BuildConfig.DEBUG`; runtime broadcast
  is a no-op, verified on device.)
- StreamBoost Pro stays locked in the release UI ("Requires the existing Premium").

## 4. Local release certification (redroid Android 16, `localhost:5556`)

Harness: `harness/b2_release_cert_local.py` (adb-driven release-build certification; adapts the
Emuly-API harness `harness/b2_release_cert.py`). **21 / 21 checks PASS**:
`research/4.2-evidence/release-cert/local-cert.tsv`, `release-cert-local.json`, screenshots in
`research/4.2-evidence/release-cert/screens/`.

| Area | Checks | Result |
|---|---|---|
| Home | title, Home/Network/Settings tabs, folders-only home, search, folder cards | PASS |
| Settings | Appearance, Playback, Library, Hidden folders, About; Playback subpage "Resume Playback / Auto Play Next / Background audio" | PASS |
| Network | header, URL entry UI, StreamBoost row, Pro locked | PASS |
| Release bypass | debug broadcast ignored, `run-as` rejected, Pro locked | PASS |
| Release consumes 4.2 player | external `ACTION_VIEW` on `content://media/external/video/media/59` opens `Player4Activity` (pid 44713, PSS ~133 MB), screenshots show rendered video frame with timestamp 00:00:12 | PASS |
| Stability | no `FATAL EXCEPTION`, no ExoPlayer playback error in logcat | PASS |

Note: API 36 blocks direct `file:///sdcard/...` reads for a scoped-storage app (`EACCES`), so the
external-open check used a MediaStore `content://` URI — the same path a real "open with" uses.
The first failed attempt is recorded in the harness history; it was a fixture-URI limitation, not
an app defect.

## 5. Carried-forward evidence (from earlier rounds, not re-run here)

- Round-27 audit (`docs/4.2/audit/round-27-glm.md`): 8 findings, all fixed (`AUDIT_FIX_HISTORY.md`).
- 90-minute uninterrupted soak, 4K/AV1 compat matrix, 12 Mbps high-bitrate benchmark, Pro-cache
  startup check: `docs/4.2/ADVANCED_COMPAT_PERF_CHECKPOINT.md`, `research/4.2-evidence/{stability,compat,bench,hardening}`.
- Audio-offset seek smoke: `research/4.2-evidence/compat/audio_offset_sync.txt` (offset +300 ms
  applied, drift small after seek, negative offset clamps).

## 6. Verdict

**CONDITIONAL PASS for release readiness.** The release variant compiles, shrinks cleanly, passes
both unit-test variants, contains no debug/entitlement bypass, and passes the 21-point release
UI/playback certification on Android 16.

Remaining release-blocking items (unchanged, owner decisions):
1. **Signing** — the release APK is unsigned; a release keystore/Play App Signing setup is required
   before any store upload (BUG18 signing history remains documented in `docs/SECURITY_AUDIT.md`).
2. **Google Play publication** — not performed (explicit instruction).
3. **Cloud-device note** — the Emuly cloud phone was stopped and could not be restarted during this
   pass (its start endpoint returned `409 github_refused / billing`). The release certification ran
   on the local Android 16 redroid emulator instead; earlier Emuly evidence from rounds 22–27 stands
   unchanged.

## 7. Limitations

- The release certificate covered home, settings, network, bypass and local playback; a long soak
  and network-stream matrix were not re-run on the release variant (they were verified on the
  preview variant from the same source in rounds 23–27).
- Notification action buttons were not tapped through the system shade in this pass; the only
  related change is the action-name namespace (constants are private and self-consistent).
- Emuly cloud phone unavailable (billing) as described above.

## 8. 2026-12-28 Complete Engineering Audit Addendum (`reconcile/4.2-ta-fixes`, PR #12)

- Reconciled `origin/develop/4.2` (`01dbab4`) with `audit/4.2-traceability-checkpoint` (`5822e2d`), porting all missing verified fixes (TA-01/04/05/06/12/13/14/15) and completing a full project-wide engineering audit fixing:
  - `Player4NotificationService` ownerless-engine leak (`peek()`-only `onCreate()`) + Android 8+ foreground-service crash race (`startForeground()` + `stopForeground(STOP_FOREGROUND_REMOVE)` on early stop),
  - Serialized `applyStreamCacheLimit()` on `StreamBoostRuntime.ioExecutor` + `StreamBoostCache` generation invalidation for active `CacheRoutingDataSource`s,
  - `Player4Activity.onNewIntent()` / `recreateForPrefs` adopt-only lifecycle fix (caught live by CI `emulator-qa` on `bg:on`: keeps original launch intent on live adopt and preserves active queue/index/URI-grant without `EXTRA_ADOPT` across engine-rebuild recreations),
  - `Player4Activity.onStart()` live palette refresh + PiP drawer/dialog/HUD hiding,
  - Unified `TransportLayout` (`>= 48 dp` width for all 6 portrait controls from `320 dp` to landscape, shared with `ChromeTap`),
  - Playback UI/UX fixes (buffering spinner + `adopt()` sync, inset-aware HUDs/toast, live scrub remaining clock & active `SeekBar` thumb, `SeekBarAccessibility`, dynamic hold-speed & seek-step labels, 48 dp `UnlockChip` & dialog chips, AMOLED preview Light-tap fix, production 4.2 Help/Open copy, 3 `ObsoleteSdkInt` removals).
- Verification: `testPreviewUnitTest` **466/466 PASS**, `testReleaseUnitTest` **466/466 PASS**, `lintRelease` **0 errors, 28 warnings**, `assemblePreview` (`30,916,010 B`), `assembleRelease` (`8,283,375 B`), `bundleRelease` (`12,279,883 B`), `tools/check_42_manifest.py` **3/3 PASS**, plus free GitHub Actions CI run `52272592122` (`unit-and-lint` + x86_64 `-PrenderQa` 18 renders + 16 KB ELF/zipalign + KVM Android 14 `emulator-qa` incl. sidecar `.srt` and `bg:on`/`bg:off` engine transitions — ALL PASS).
- Detailed matrix, hashes, and owner checklists: `docs/4.2/TRACEABILITY_AUDIT.md`.
- Assessment: **READY TO MERGE into `develop/4.2`**; **CONDITIONALLY READY for Play Store release** (physical-device, Play Billing sandbox with `SK_PLAY_PUBLIC_KEY`, and production-signed `3.5.2 → 4.2` upgrade remain owner-BLOCKED).
