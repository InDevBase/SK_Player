# SK Player 4.2.0 — Final Independent Production Security Audit & Release Readiness Report

**Date:** 2027-01-01  
**Branch:** `design/4.2-ux-sprint` (Feature Freeze Declared; PR #12 not merged, `develop/4.2` & Play Console untouched)  
**Verified Release Candidate Commit:** `5526fcbc9e3386c8dd42b4ca04d41e5b21f7812a`  
**CircleCI Verification:** Pipeline **#19** — `build-and-unit-test` (#35 `SUCCESS`) + `emulator-qa` Android 14 KVM (#36 `SUCCESS`, `226/226` PASS, `0` FATAL across `59,901` logcat lines)  
**Target Package:** `com.skplayer.app` (`versionCode = 29`, `versionName = 4.2.0`, `minSdk = 26`, `targetSdk = 36`)  
**Highest Prior Version Verified:** `3.5.2` (`versionCode = 27` on `release/3.5.2-maintenance` and `SK-Player-3.5.2-release.apk`); `4.1.0` (`versionCode = 28` on `develop/4.1`). `versionCode = 29` is strictly greater than all existing branches and shipped APKs (verify against Play Console internal/closed/production tracks before upload).

---

## 1. Vulnerability Register & Security Audit Findings

| ID | Severity | Area | Finding | Resolution & Verification | Status |
|---|---|---|---|---|---|
| `SEC-01` | **HIGH** | HTTP / Credential Warnings | 4.2 `B2NetworkContent` and `Player4Activity` omitted the legacy `S-03`/`S-10`/`S-11` warnings for cleartext `http://` links and inline `user:password@` URLs; `UriSafety.hasCredentials` ran `Uri.parse` before regex matching. | Added inline credential & cleartext HTTP warnings in `B2NetworkScreen.kt`, non-blocking in-player link-security toasts in `Player4State.openQueue()`, and regex-first `UriSafety.hasCredentials()`. Verified by `FinalSecurityAuditTest`. | **FIXED** |
| `SEC-02` | **HIGH** | Backup Exclusions & History Wipe (`S-14`/`S-18`) | `sk_player_p4.xml`, `sk_player_background.xml`, and `sk_stream_boost.xml` were not excluded in `backup_rules.xml` / `data_extraction_rules.xml`; `B2App.clearHistory()` did not clear `SessionStore` (`sk_session.xml`) or `sk_player_queue.xml`. | Added all 3 files to `backup_rules.xml` and `data_extraction_rules.xml` (`cloud-backup` & `device-transfer`); updated `B2App.clearHistory()` to wipe `PlaybackHistory`, `SessionStore`, and `sk_player_queue`. | **FIXED** |
| `SEC-03` | **MEDIUM** | Malicious Media Parser Robustness | `VideoKeyframeAwareMatroskaExtractor` buffered `RawCuePoint` and `CueTrackPosition` objects without upper bounds, creating an OOM DoS risk on crafted MKV files with millions of CuePoints. | Added strict defensive caps (`MAX_BUFFERED_CUES = 100_000`, `MAX_POSITIONS_PER_CUE = 64`, `MAX_VIDEO_TRACKS = 32`). Verified by `FinalSecurityAuditTest`. | **FIXED** |
| `SEC-04` | **MEDIUM** | Redirect Security & Release Logging Hygiene | `Media3Backend` and `StreamBoostRuntime` relied on implicit `DefaultHttpDataSource` redirect defaults; `Player4NotificationService` logged raw exception text under `"SKDEBUG"` and passed unsanitized media titles to lockscreen notifications. | Explicitly configured `DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(false)` in both classes; sanitized notification title via `UriSafety.safeLabel()`; replaced `"SKDEBUG"` with `"SkNotifService"` logging only exception class name; added `SKDEBUG` to `check_release_security.py`. | **FIXED** |
| `SEC-05` | **MEDIUM** | Billing Account-Switch `PENDING` Edge Case | `EntitlementPolicy.evaluate()` retained cached `ACTIVE` on any `PENDING` purchase even if the pending token belonged to a different Play account (`tokenHash` mismatch). | Bound `PENDING` cache retention strictly to matching `EntitlementCodec.tokenHash(pending.token) == cache.tokenHash`. Preserves all `ACL-01..ACL-20` rules while preventing cross-account pending inheritance. Verified by `FinalSecurityAuditTest`. | **FIXED** |
| `SEC-06` | **CRITICAL (CONFIG)** | Production `SK_PLAY_PUBLIC_KEY` | `SK_PLAY_PUBLIC_KEY` is **not** provisioned in this build environment (`BuildConfig.PLAY_PUBLIC_KEY = ""`). Fail-closed verified (`Premium.key == null`, `canBuy == false`, `validPlaySignature == false`), so no forged grant or unverified purchase is possible, **but Premium checkout cannot work in Play Store until built with the owner's Play Console RSA Licensing Public Key.** | Owner must rebuild final upload AAB with `-PSK_PLAY_PUBLIC_KEY=<Play Console Base64 RSA Public Key>` before Play Store upload. | **OPEN — OWNER RELEASE BLOCKER** |

---

## 2. Independent Audit Verification by Domain

### A. Billing, Entitlement, Crypto & Account Changes
- **Signature Verification (`PlaySignature.kt`, `Premium.kt`):** Verifies Google Play's `SHA1withRSA` signature over exact `originalJson` bytes, checks `packageName == app.packageName`, `purchaseToken.isNotBlank()`, and `SKU in products` (`skplayer_ad_free_lifetime`). Fails closed (`false`) if `PLAY_PUBLIC_KEY` is missing, malformed, or tampered (`FinalSecurityAuditTest.playSignatureFailsClosedWhenKeyIsNullOrTampered`).
- **Pending, Refunds, Offline Cache & Account Changes (`EntitlementPolicy.kt`, `EntitlementStorage.kt`, `EntitlementCodec.kt`):**
  - `PENDING` and `UNSPECIFIED` never grant Premium; cross-account `PENDING` never inherits prior account's cache (`SEC-05`).
  - Refunds / account switches with authoritative empty Play inventory return `REVOKED`, immediately clearing `EntitlementStore`, resetting `EmeraldLauncher → ClassicLauncher`, and falling back live playback to free **Professional Power** without interrupting playback.
  - Offline lifetime cache is HMAC-SHA256 sealed using a non-extractable Android Keystore `SecretKey` (`sk_player_entitlement_seal_v1`) with constant-time MAC verification. Hand-edited or restored prefs fail verification and are deleted.
  - Client-only threat-model limit honestly noted: rooted device with patched APK requires server-side verification (deferred by owner decision D2).

### B. Release-Only Debug & Premium Tester Isolation
- **Static DEX Verification (`tools/check_release_security.py`):** **PASS** — Scanned Release `classes.dex`: `0` occurrences of `sk_test_entitlement`, `registerDebugBridge`, `Debug bridge is disabled in release builds`, `com.skplayer.app.DEBUG`, `Premium Feature Tester`, `PREVIEW BUILD ONLY`, or `SKDEBUG`.
- **Runtime Verification (Installed Signed Release APK on Android 11):**
  - `run-as com.skplayer.app id` → **REJECTED** (`android:debuggable=false`).
  - `am broadcast -a com.skplayer.app.DEBUG --es cmd report` and `entitlement:on` → **0 `SKSTATE` log lines** (completely stripped/ignored).

### C. Exported Components, Intents, URI Permissions & FileProvider
Verified directly on binary Release APK `AndroidManifest.xml` via `aapt2 dump xmltree` and `tools/check_42_manifest.py`:
- `MainActivity` (`exported="true"`): Launcher target + `ACTION_VIEW` for `content`/`file`/`http`/`https`/`rtsp`; every external intent validated centrally by `StreamLinks.acceptsExternal()`; provider `DISPLAY_NAME` sanitized via `UriSafety.safeLabel()`.
- `ClassicLauncher` (`enabled="true"`, `exported="true"`) and `EmeraldLauncher` (`enabled="false"`, `exported="true"`): Launcher aliases targeting `MainActivity`.
- `PlaybackService` (`exported="true"`, `foregroundServiceType="mediaPlayback"`): Required for Media3 `MediaSessionService`; `SessionCallback.onConnect` strictly enforces `controller.isTrusted || controller.packageName == packageName`.
- `Player4Activity` (`exported="false"` in Release): Private internal player; `PiP` & `ACTION_AUDIO_BECOMING_NOISY` receivers registered with `RECEIVER_NOT_EXPORTED`; all `PendingIntent`s use `FLAG_IMMUTABLE` and `.setPackage(packageName)`.
- `Player4NotificationService` (`exported="false"`, `foregroundServiceType="mediaPlayback"`): Private service; all notification `PendingIntent`s `FLAG_IMMUTABLE`.
- `androidx.core.content.FileProvider` (`exported="false"`, `grantUriPermissions="true"`, `authorities="com.skplayer.app.fileprovider"`): Restricted exclusively to `external-files-path` `Pictures/SK Player Captures/`.

### D. Network Security, Backup, Privacy & Dependencies
- **Network (`network_security_config.xml`):** Trusts system CAs only (no user/custom CAs). Cleartext permitted only for user-supplied stream URLs (app has no backend, analytics, or ads); explicit `allowCrossProtocolRedirects(false)` blocks silent HTTPS→HTTP downgrades (`SEC-04`); per-link HTTP & inline-credential warnings surfaced in both B2 Network and Player (`SEC-01`).
- **Backup & Data Extraction (`backup_rules.xml`, `data_extraction_rules.xml`):** Excludes all 14 privacy/entitlement/playback SharedPreferences files (`sk_positions`, `skplayer_library`, `sk_session`, `sk_player_queue`, `sk_player_sync`, `sk_player_ab_repeat`, `sk_b2_streams`, `sk_player_p4`, `sk_player_background`, `sk_stream_boost`, `sk_player_entitlement`, `sk_premium_tools`, `sk_test_entitlement`, `sk_stream_boost_diag`) from both cloud backup and device-to-device transfer.
- **Secret Scan:** `0` hardcoded API keys, private keys, or password literals in `app/src/main/`.
- **Live OSV Dependency Scan (`https://api.osv.dev/v1/querybatch`, HTTP 200, 2027-01-01):** 15 direct Maven coordinates queried (`billing:8.3.0`, `media3-*:1.4.1`, `core-ktx:1.13.1`, `activity-compose:1.9.2`, `compose`, `coroutines:1.8.1`, `kotlin-stdlib:2.0.20`, `junit:4.13.2`) → **0 advisories returned**. (Honest limitation: OSV Maven coverage for AndroidX is partial and transitive deps rely on CI lockfile scans.)

### E. Release Candidate Artifacts, Signing & 16 KB Compatibility
Signed exclusively with the authorized production upload key (`/home/ubuntu/.sk-keys/sk-upload.jks`, alias `sk-upload`; no replacement key created, no credentials exposed):

| Artifact | Path | Size | SHA-256 | 16 KB Alignment | Signature |
|---|---|---|---|---|---|
| **Release AAB** | `artifacts/4.2/release-rc2/SK-Player-4.2.0-release.aab` | 13 MB | `b657202b07702216f0d9cc23e3ea869418e388446cca80b293fdbfaa7f7d553d` | **PASS** (4/4 ABIs `>= 0x4000`) | `jarsigner` RSA-4096 `SHA256withRSA` |
| **Verification Release APK** | `artifacts/4.2/release-rc2/SK-Player-4.2.0-release.apk` | 8.1 MB | `b9ea6fd6db6aeeb5d405527951ec153909bac1b2971307a0f0837b5c5f791809` | **PASS** (`zipalign -c -P 16 4` + 4/4 ABIs) | `apksigner` v2 + v3 VERIFIED |

- **Signing Certificate Fingerprint (100% identical to shipped `SK-Player-3.5.2-release.apk`):**
  - Subject DN: `CN=SK Player Upload, OU=Release, O=SK Player, C=IN`
  - Key Algorithm: `RSA 4096-bit`
  - SHA-256: `D1:87:24:BE:A8:05:6F:93:4D:D8:98:59:6C:8B:F5:C2:B4:BD:B8:EC:55:55:EB:C8:C4:C4:42:1B:99:6D:99:30`
  - SHA-1: `EC:8F:1E:5D:36:C1:9C:62:94:39:C6:73:2B:D5:82:B7:A6:87:AE:61`

### F. Verified Production-Signed Upgrade Migration (`3.5.2 → 4.2.0`)
Executed live on Android 11 (`localhost:5555`) using the exact upload-key-signed `SK-Player-3.5.2-release.apk` (`versionCode=27`) → `adb install -r` (in-place, no uninstall) → `SK-Player-4.2.0-release.apk` (`versionCode=29`):
- In-place upgrade succeeded (`Success`, `versionCode 27 → 29`, `versionName 3.5.2 → 4.2.0`).
- Zero crashes (`0 FATAL EXCEPTION`), Continue Watching + all 10 folders preserved (`artifacts/4.2/release-rc2/upgrade_01..04*.png`), external `ACTION_VIEW` played `feature_small.mkv` cleanly in 4.2.0 Professional Power, `run-as` rejected, `com.skplayer.app.DEBUG` ignored.
- Unit & Robolectric migration tests (`541/541` Preview & Release PASS) verify non-destructive migration of `sk_positions`, `sk_player_settings`, `sk_player_subtitle_style`, `landscape_seek_buttons` (`P2-05`), and `skplayer_library` hidden folders.

---

## 3. Release Readiness Checklist & Remaining Limitations

| Gate | Status | Notes |
|---|---|---|
| Preview & Release JVM Unit Tests (`541/541`) | **PASS** | 47 suites, 0 failures, 0 errors, 0 skipped |
| CircleCI Pipeline #19 (`5526fcb` — `#35` + `#36`) | **PASS** | `build-and-unit-test` SUCCESS + Android 14 KVM `emulator-qa` `226/226` PASS, `0` FATAL across `59,901` lines |
| Release Lint (`:app:lintRelease`) | **PASS** | 0 errors |
| Static Release Security, Manifest & Native-Lib Gates | **PASS** | 0 debug symbols, `AD_ID` absent, 4 allow-listed `.so` |
| 16 KB ELF & `zipalign -P 16` Compatibility (APK + AAB) | **PASS** | All 4 ABIs `PT_LOAD >= 0x4000` |
| Upload-Key Signing Continuity (`3.5.2 → 4.2.0`) | **PASS** | Exact match `D1:87:24:BE:...99:30`; live in-place upgrade PASS |
| **Play Licensing Public Key (`SK_PLAY_PUBLIC_KEY`)** | **BLOCKED (OWNER)** | Must supply `-PSK_PLAY_PUBLIC_KEY=<Base64>` before Play upload |
| **Play Console `versionCode` Check** | **VERIFY IN CONSOLE** | `versionCode=29` exceeds all Git branches (highest shipped `3.5.2` = `27`); confirm no higher draft in Play Console |
| **Round 3 Physical-Device QA (Galaxy S22 + Pixel 6)** | **PENDING (HULK)** | Verify Round 2 fixes (`R2-01..R2-04`) + in-hand gesture feel on hardware |
| **Physical Acoustic / BT / Wired Volume Boost & 4K Thermal Soak** | **BLOCKED (HARDWARE)** | `R2-T021`, `R2-T070..T072`, `R2-T079` require physical device accessories & audio measurement |
| **Play Billing Live Sandbox (Purchase / Restore / Refund)** | **BLOCKED (PLAY CONSOLE)** | Requires Play Internal Testing track + `-PSK_PLAY_PUBLIC_KEY` build |
| **AC-3 / E-AC-3 Software Decoding (`R2-02`)** | **KNOWN LIMITATION** | Truthful container discovery & compatibility notice shipped; plays where OEM device decoder exists; bundled FFmpeg software fallback withheld pending owner LGPL/Dolby legal decision (`docs/4.2/R2_02_CODEC_COMPATIBILITY_EVALUATION.md`) |
| **Play Store Upload / Production Merge** | **HELD (BY INSTRUCTION)** | Not uploaded, not merged, not published |

**Final Verdict:** **RELEASE CANDIDATE VERIFIED — HELD FOR OWNER SIGN-OFF & `SK_PLAY_PUBLIC_KEY` REBUILD.**
Do not upload the unsigned-key (`PLAY_PUBLIC_KEY=""`) AAB to Play Store production until rebuilt with `-PSK_PLAY_PUBLIC_KEY=<Play Console RSA Licensing Public Key>`, signed with `sk-upload.jks`, and cleared by Hulk's Round 3 physical-device & Play Internal Testing checks.
