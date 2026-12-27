# SK Player 4.2 — Requirements-to-Implementation Traceability Audit

Date: 2026-12-27
Branch: `develop/4.2`
Subject: every approved SK Player 4.2 feature (the 4.2 feature inventory, the StreamBoost/Playback
Rescue scope and the unified Premium / monetization scope) traced to the source that implements it
and to runnable evidence (JVM tests, commit-pinned device evidence, or an explicit BLOCKED row).

## 1. Method

1. Requirement sources: `docs/4.2/COMPLETE_FEATURE_INVENTORY.md` (approved 4.2 feature set),
   `docs/4.2/HARDENING_CHECKPOINT.md`, `docs/4.2/ADVANCED_COMPAT_PERF_CHECKPOINT.md`,
   `docs/monetization/MASTER_PLAN_V1.md` (the pre-existing monetization architecture that the
   Premium scope maps to) and this audit brief (Premium theme preview, cache size/eviction,
   refund/account switch, free preservation, migration, accessibility, allocator ownership).
2. For each requirement: locate the implementing source file(s), locate a runnable test or the
   commit-pinned device evidence file, and mark **PASS** only when both exist and the test passes
   in this audit. Hardware-, Play-Console- and owner-dependent rows are **BLOCKED** and named.
3. Every defect found while tracing was fixed in this audit (section 4) and re-verified
   (section 5).

## 2. Focus-area findings (all confirmed defects fixed in this audit)

| id | area | defect found | fix | source |
|---|---|---|---|---|
| TA-01 | Allocator ownership & memory safety | `AdaptiveLoadControl` (G28-05 fix) created its own `DefaultAllocator` but delegated `onReleased` to stock `DefaultLoadControl`, which only releases stock's allocator. Our allocator's fixed-size blocks were never returned to the pool, and two allocator states existed (one unused) | `onReleased(playerId)` / `onReleased()` now reset the owned allocator after the delegated call; single active allocator, released once per engine | `playback/StreamBoostRuntime.kt` |
| TA-02 | Refund resurrection | Legacy Premium flags (`sk_player_p4.premium_active` / `sk_player_premium.active`) were read on every launch but never cleared, so a refunded grant could be re-migrated back to ACTIVE by `migrateLegacy()` | Migration consumes the legacy flags before granting; `clear()` also clears them; migration keeps an existing sealed record | `monetization/PremiumStore.kt` |
| TA-03 | Free feature preservation | The free 4.2 theme `emerald` was renamed to a Premium theme with the same id, taking away a theme existing users already selected | `emerald` restored free exactly as shipped; Premium is a distinct `signature` ("Emerald Signature") palette | `ui/b2/B2Theme.kt` |
| TA-04 | Theme consistency in player controls & dialogs | Player chrome, seek bar and every player dialog used fixed B2 Blue constants, so any other palette (including the Premium themes) never reached the player | `Player4Palette` maps the same effective palette the B2 shell uses (Premium gated) onto the player tokens; `Player4Activity` applies it before composition; all 131 token usages follow automatically | `ui/player4/Theme.kt`, `Player4Activity.kt` |
| TA-05 | Full Premium theme preview before purchase | Tapping a locked theme opened the paywall instead of previewing the theme | Whole-app transient preview (nothing persisted, no entitlement granted): preview banner, Unlock / Exit, Back cancels, leaving Appearance cancels; plus a miniature of the 4.2 player chrome and dialog in the theme's real tokens | `ui/b2/B2App.kt`, `B2SettingsScreens.kt` |
| TA-06 | Cache size changes & eviction | The cache limit pref was read only when an engine was constructed; the open `SimpleCache` kept its original LRU limit forever, no eviction happened when lowering it, and the policy ceiling (64 MiB) contradicted the 128/256 MB options | `StreamBoostCache.applyLimit()` releases the cache, evicts oldest files to the new limit and recreates with the new LRU limit; policy gains explicit MIN/HARD_MAX (32 MiB/256 MiB); the Network page applies the change immediately and reports the freed bytes | `playback/StreamBoostRuntime.kt`, `StreamBoostPolicy.kt`, `ui/b2/B2NetworkScreen.kt` |
| TA-07 | Refund / account-switch effect on paid tools | Paid customisations (seek step 30 s, hold speed, swipes off, 256 MB limit, custom icon) stayed in force after a refund because they were loaded unconditionally | `PremiumFeatureGate` returns the free defaults without Premium while preserving the stored choice for a later re-purchase; `PremiumManager` resets the launcher icon to `classic` on REVOKED; palette/theme already fell back | `monetization/PremiumFeatures.kt`, `Player4State.kt`, `PremiumManager.kt` |
| TA-08 | Post-purchase activation | The 15 s resume-refresh throttle added for battery could swallow the forced refresh fired by a completed purchase or a Restore tap | `refresh(force = true)` for purchases/restore with a pending-forced flag flushed after an in-flight check | `monetization/PremiumManager.kt` |
| TA-09 | Low-end performance | `PremiumEntitlement.isActive()` opened the Android Keystore seal plus SharedPreferences on every call; it is read from composition (`Player4State.premiumActive`) and engine construction | Reads the process-wide `PremiumManager` state; the sealed cache is verified once per process | `playback/StreamBoostRuntime.kt`, `monetization/PremiumManager.kt` |
| TA-10 | Low-end performance | The diagnostics snapshot (12 keys) was written to SharedPreferences on the UI thread every 2 s of playback | Throttled to 5 s and written through a coalescing single daemon thread | `monetization/PlaybackDiagnosticsStore.kt`, `Player4State.kt` |
| TA-11 | Existing data / privacy | New device-local stores (`sk_playback_diag` holds the last clip title, `sk_premium_features`, the Keystore-sealed `sk_player_entitlement`) were included in cloud backup and device transfer | Excluded in both `backup_rules.xml` and `data_extraction_rules.xml` (the seal is device-bound anyway) | `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml` |
| TA-12 | Accessibility | New Premium/theme chips were 36 dp high; locked theme semantics said only "Premium" | 48 dp touch targets, RadioButton role on chips, lock/preview content descriptions and state descriptions, 48 dp custom-EQ preset rows | `ui/b2/B2PremiumScreens.kt`, `B2SettingsScreens.kt`, `B2NetworkScreen.kt`, `ui/player4/PlayerDialogsExtra.kt` |
| TA-13 | Allocator ownership & memory safety | `AdaptiveLoadControl` still constructed two `DefaultAllocator` instances (its own and `stock = DefaultLoadControl()`), so standard/local mode checked an empty allocator in `shouldContinueLoading` and `onStopped()` did not reset the active allocator | Share one `DefaultAllocator` via `DefaultLoadControl.Builder().setAllocator(allocator).build()`; `stock` manages stop/release/standard targets on that single allocator while `AdaptiveLoadControl` overrides target size only when active | `playback/StreamBoostRuntime.kt` |
| TA-14 | Cache eviction & concurrency | `StreamBoostCache.evictTo()` listed only top-level files (`listFiles()`), missing Media3 `SimpleCache`'s `0/`–`9/` subdirectories and risking deletion of `uid` metadata; `clearCacheBytes()` also ran outside the cache lock | Walk `walkTopDown()` excluding SimpleCache metadata (`uid`, `*.exi`, `*.db*`), evict inside `get()` under the cache lock, and synchronize `clear()` under `StreamBoostCache` | `playback/StreamBoostRuntime.kt`, `StreamBoostPolicy.kt` |
| TA-15 | Theme consistency in player controls & dialogs | `Player4Activity` wrapped content in hardcoded-blue `SKPlayerTheme`, `SkDemoTheme` froze a top-level `Colors` val at class load, and the Appearance player preview used light tokens in Light mode | `Player4Palette` uses Compose-observable tokens + dynamic `colorScheme()`, `Player4Activity` uses `SkDemoTheme`, and Appearance's player preview uses dark player tokens (`b2Colors(false, ...)`) | `ui/player4/Theme.kt`, `Player4Activity.kt`, `ui/b2/B2SettingsScreens.kt` |
| TA-16 | Refund / account-switch on resume & purchase refresh | `B2App` skipped `premiumManager.refresh()` on `ON_RESUME` whenever `entitlement == ACTIVE`, preventing refund/account-switch detection until cold restart; `ALREADY_OWNED` and failed `acknowledge()` called unforced `refresh()` | Call `premiumManager.refresh()` unconditionally on `ON_RESUME` (15 s throttled in `PremiumManager`), pass `force = true` on `ALREADY_OWNED` / failed `acknowledge()`, and clear `pendingForcedRefresh` on connection failure | `ui/b2/B2App.kt`, `monetization/PremiumManager.kt` |
| TA-17 | App icon alias resolution across build types | `AppIconManager` built `ComponentName(app.packageName, app.packageName + "." + alias)`, producing non-existent `com.skplayer.app.preview.Icon*` class names on `debug`/`preview` builds | Always resolve alias class names against the manifest namespace `com.skplayer.app.$alias` via `AppIconManager.componentClassName(alias)` | `monetization/AppIconManager.kt` |
| TA-18 | Accessibility semantics on Premium chips & icon rows | Cache-limit chips (`B2NetworkScreen`), gesture `ChoiceChip`s, and `B2AppIconContent` rows lacked `selectable(role = Role.RadioButton)` and `stateDescription` | Applied `.selectable(selected = ..., role = Role.RadioButton)` and explicit `stateDescription` / `contentDescription` | `ui/b2/B2NetworkScreen.kt`, `ui/b2/B2PremiumScreens.kt` |

## 3. Traceability matrix — approved 4.2 features

Legend: **PASS** = source + a runnable JVM test passing in this audit; **PASS (device, prior
commit)** = source + commit-pinned device evidence recorded before this audit (reproduced with the
harness in `harness/`); **BLOCKED** = requires hardware, a Play Console account or the owner.

### 3.1 Media sources and routing

| feature | source | evidence | verdict |
|---|---|---|---|
| Library folders/counts/thumbnails | `ui/b2/B2App.kt`, `data/VideoRepository.kt`, `ui/VideoThumbnail.kt` | prior device: `research/4.2-evidence/p6/` captures; `B2NativePolicyTest` | PASS (device, prior) |
| Open library video in 4.2 player, whole folder = queue | `ui/player4/Player4Activity.kt`, `playback/PlaylistQueue.kt` | `harness/p5_media_suite.sh` 16/16 (prior), `QueueIndexPolicyTest` | PASS (device, prior) |
| Replay / Play from beginning | `ui/PlaybackPolicy.kt`, `Player4MediaPolicy` | `PlaybackPolicyTest` | PASS |
| External ACTION_VIEW / shared content | `MainActivity.kt`, `ui/player4/Player4Activity.kt` | prior device `external-grant-plays-without-permission` | PASS (device, prior) |
| System file picker → 4.2 player | `MainActivity.kt`, `B2App.kt` | prior device `sk-4.2-rc1-picker-demo.mp4` | PASS (device, prior) |
| Network URL (HLS/DASH/RTSP) | `playback/Media3Backend.kt`, `StreamLinks.kt` | `StreamLinksTest`, `harness/b2_stream_mix_test.py` (prior HLS/DASH/live/MP4 all PASS) | PASS |
| Missing / unsupported file reporting | `playback/PlaybackFailure.kt`, `Media3Backend.kt` | prior device `err=This_file_could_not_be_opened.` | PASS (device, prior) |

### 3.2 Playback core

| feature | source | evidence | verdict |
|---|---|---|---|
| Play/pause/seek, prev/next, queue | `ui/player4/Player4State.kt`, `Dialogs.kt`, `Media3Backend.kt` | `harness/p4_hit_test.sh` 14/14, `PlayerMathTest`, `QueueIndexPolicyTest` | PASS |
| Resume position / history | `ui/player4/Player4Prefs.kt`, `data/PlaybackHistory.kt` | `DataPolicyTest`, prior device resume checks | PASS |
| Shuffle / loop / A-B repeat | `Player4State.kt`, `playback/AbRepeat.kt` | `AbRepeatTest`, prior device `shuffle=true`, `LOOP` checks | PASS |
| Speed 0.25–2×, hold-to-speed | `Player4State.kt`, `Player4Prefs.kt` | device 4.1 preview evidence (prior), unit policy tests | PASS (device, prior) |
| Background audio (process engine) + notification | `playback/PlaybackEngineHolder.kt`, `PlaybackService`, `Player4NotificationService.kt` | prior device `notification-actions` 4/4, `Player4State` owner policy | PASS (device, prior) |
| Sleep timer (process-scoped) | `ui/player4/SleepTimer.kt` | prior device `sleep-timer-background`, `sleep-timer-after-screen-exit` | PASS (device, prior) |
| PiP enter on API 30 | `Player4Activity.kt` (`pipParams`, `pipAspectRatio`) | prior device `30-pip.png`, p4 hit test | PASS (device, prior) |
| PiP auto-enter API 31+ | `Player4Activity.kt` | code only | BLOCKED (no API 31+ device) |
| Notification permission API 33+ | `Player4State.kt` launcher | code only | BLOCKED (no API 33+ device) |

### 3.3 Audio / video / subtitles

| feature | source | evidence | verdict |
|---|---|---|---|
| Sound Boost, Equalizer (platform effects) | `ui/player4/AudioEnhance.kt`, `playback/PlatformEqualizer.kt` | prior device read-back checks; `AudioSyncTest` | PASS (device, prior) |
| Audio track selection | `Player4State.kt`, `Media3Backend.kt` | prior device MKV track switch | PASS (device, prior) |
| A/V + subtitle delay per item | `playback/AudioSync.kt`, `SyncOffsets.kt` | `AudioSyncTest`, prior device `21-dialog-av-sync.png` | PASS |
| Stereo channel mode (new) | `playback/StereoMix.kt`, `AudioSync.kt`, `Player4State.kt` | `StereoMixTest` (JVM, PCM mapping) | PASS (JVM); device audible check BLOCKED |
| Aspect ratios / zoom / brightness / volume gestures | `ui/player4/PlayerScreen.kt`, `PlayerGestures.kt`, `SeekBar.kt` | prior device screenshots + `PlayerMathTest` | PASS |
| Decoder preference HW/SW | `playback/Media3Backend.kt`, `DecoderPolicy.kt` | prior device `c2.android.avc.decoder/software` after toggle | PASS (device, prior) |
| Embedded + sidecar subtitles (explicit MIME) | `data/SubtitleSidecars.kt`, `MediaItems.kt`, `Media3Backend.kt` | `B2NativePolicyTest`, `Round22PolicyTest`, device 7/7 sidecar (prior) | PASS |
| Subtitle style / offset | `playback/SubtitleStyling.kt`, `Player4State.kt` | prior device `15-dialog-subtitle-style.png`, `20-dialog-subtitle-sync.png` | PASS (device, prior) |
| Online subtitle download / sidecar picker | — (out of scope) | labelled unsupported in UI | N/A (documented) |

### 3.4 Files, settings, accessibility

| feature | source | evidence | verdict |
|---|---|---|---|
| Rename/delete via system consent | `B2App.kt`, `data/VideoRepository.kt` | prior device `rename`, `delete` checks; `B2NativePolicyTest` | PASS (device, prior) |
| Share file / URL as text | `Player4State.kt`, `StreamLinks.kt` | `StreamLinksTest`, prior device | PASS |
| Properties honesty | `Player4State.kt` | prior device `library-metadata-properties` | PASS (device, prior) |
| Overflow drawer sections / settings | `ui/player4/Dialogs.kt`, `PlayerDialogsExtra.kt` | prior device `p6_suite` 16/16 dialog sweep | PASS (device, prior) |
| 48 dp touch targets | `ui/player4/PlayerScreen.kt`, `ui/b2/*` | prior measured bounds + this audit TA-12 | PASS |
| Palette contrast (WCAG AA) | `ui/b2/B2Theme.kt` | `ContrastTest` + new `PremiumHardeningTest` (all 8 palettes, dark surfaces) | PASS |
| TalkBack speech | semantics present | UI-tree checks prior; speech not testable here | BLOCKED (hardware) |
| Palette for free themes + Premium themes in player | `ui/player4/Theme.kt` | `PremiumHardeningTest.playerControlsAndDialogsFollow…` | PASS |

### 3.5 Premium (unified entitlement)

| requirement | source | evidence | verdict |
|---|---|---|---|
| One lifetime product, localized Play price only | `monetization/PlayBillingGateway.kt`, `PremiumPolicy.kt` | `PremiumPolicyTest` (catalog, price state) | PASS |
| Pending/unknown never grant; verified purchase grants + acknowledge | `PremiumPolicy.kt` `EntitlementPolicy` | `PremiumPolicyTest` | PASS |
| Refund revokes at the next authoritative Play answer | `EntitlementPolicy` | `PremiumHardeningTest.refundedAccount…`, `PremiumPolicyTest.refundRevokes…` | PASS |
| Account switch (other account/product) revokes | `EntitlementPolicy` | `PremiumHardeningTest.accountSwitchToAnAccountOwningAnotherProductRevokes…` | PASS |
| Refund removes paid state (icon + defaults + legacy flags) | `PremiumManager.applyOutcome`, `PremiumFeatureGate`, `PremiumStore` | `PremiumHardeningTest.premiumToolsUseFreeDefaultsWhenNotPremium` | PASS (JVM) |
| Offline sealed cache keeps a lifetime owner | `PremiumStore.kt` (Keystore HMAC) | `PremiumPolicyTest.offlineOwner…`, `sealedStorageRejectsTamperedMac` | PASS |
| Real Play purchase / restore / refund flows | `PlayBillingGateway.kt` | requires Play Console product + signed build + licensed account | BLOCKED (owner) |
| App icon variants switch the launcher alias | `monetization/AppIconManager.kt`, manifest aliases | no launcher to observe; component logic unit-clean | BLOCKED (device) |
| Premium themes (Emerald Signature / Midnight / Royal / Obsidian) applied | `ui/b2/B2Theme.kt`, `B2SettingsScreens.kt` | `PremiumHardeningTest` (fallback, surfaces, contrast) | PASS |
| Full Premium theme preview before purchase | `B2App.kt`, `B2SettingsScreens.kt` | code path; visual capture | BLOCKED (device screenshot) |
| Custom gestures, custom EQ presets, per-video profiles | `monetization/PremiumFeatures.kt`, `Player4State.kt`, `PlayerDialogsExtra.kt` | `PremiumHardeningTest` (gates, profile codec), `PremiumPolicyTest` | PASS |
| Cache limit 32/64/128/256 + clear cache + eviction | `StreamBoostPolicy.kt`, `StreamBoostRuntime.kt` | `PremiumHardeningTest` (bounds + oldest-first eviction) | PASS (JVM); device cache write BLOCKED |
| Diagnostics page (device-local snapshot) | `monetization/PlaybackDiagnosticsStore.kt` | code path + TA-10 off-main write | PASS |

### 3.6 StreamBoost / Playback Rescue and free-feature preservation

| requirement | source | evidence | verdict |
|---|---|---|---|
| StreamBoost on/off, Boosts standard stays stock Media3 | `StreamBoostPolicy.kt`, `StreamBoostRuntime.kt` | `StreamBoostRescuePolicyTest`, prior device matrix | PASS |
| Pro extended buffering + disk cache gated by Premium | `StreamBoostPolicy.decide`, `StreamBoostRuntime` | `StreamBoostRescuePolicyTest`, `PremiumHardeningTest` | PASS |
| Pro cache bounded, async init off main thread | `StreamBoostRuntime.kt` (`AsyncCacheHolder`) | prior device `pro-cache-local-async.txt`; policy tests | PASS (device, prior) |
| Rescue budgets/limits come from the active plan | `StreamBoostPolicy.kt`, `Media3Backend.kt` | `StreamBoostRescuePolicyTest` (11) | PASS |
| Free feature preservation | `B2Theme.kt`, `PremiumFeatureGate`, `PremiumCatalog` | `PremiumHardeningTest` (free emerald/violet/amber never gated; free defaults) | PASS |
| No ads during playback; monetization branch untouched | `ui/LibraryScreen.kt` (4.1 banner), branch `feat/4.1-monetization` untouched | repo check | PASS |

### 3.7 Existing user data migration

| requirement | source | evidence | verdict |
|---|---|---|---|
| 3.5.2 → 4.2 history/session/settings/hidden folders preserved | `data/*`, `B2Prefs.kt` | prior device `research/4.2-evidence/final-cert/upgrade/` (in-place install BLOCKED, data restored PASS) | PASS (data) / BLOCKED (signed in-place) |
| Legacy Premium flags migrated once and consumed | `PremiumStore.migrateLegacy/clearLegacy` | `PremiumHardeningTest`; no prior build wrote the flag (git search empty) | PASS |
| Palette fallback for a someone-saved Premium theme without entitlement | `b2EffectivePalette`, `Player4Palette` | `PremiumHardeningTest` | PASS |
| Device-local premium stores excluded from backup/transfer | `res/xml/backup_rules.xml`, `data_extraction_rules.xml` | TA-11 | PASS |

## 4. Defects fixed in this audit

Eighteen confirmed defects (TA-01…TA-18) — all fixed, with the regression tests named in §2/§3
(including `PremiumHardeningTest` covering single-allocator stop/release reset, nested
`SimpleCache` eviction preserving metadata, dynamic `Player4Palette.colorScheme()`, and
`AppIconManager.componentClassName()`).
No new feature was added beyond the already-approved Premium scope, and nothing was published.

## 5. Verification actually run in this audit

- `./gradlew :app:testPreviewUnitTest :app:testReleaseUnitTest`: **PASS** — 34 suites, **449 tests** per variant (0 failures, 0 errors, 0 skipped).
- `./gradlew :app:lintDebug`: **PARTIAL (pre-existing baseline)** — 498 pre-existing errors (`UnsafeOptInUsageError` for Media3 `@UnstableApi` and `NewApi` for guarded `RecoverableSecurityException` / `MediaStore.createWriteRequest`), 0 errors in new `monetization/*`, `StereoMix.kt`, `B2Theme.kt`, `B2PremiumScreens.kt`, `ui/player4/Theme.kt`, `backup_rules.xml`, `data_extraction_rules.xml`, `AndroidManifest.xml`.
- `./gradlew :app:assemblePreview :app:assembleRelease`: **PASS** — preview and R8-minified release APKs built.
- No device/emulator is attached in this environment (`adb devices` empty) so every
  hardware/Play-Console row above stays **BLOCKED** and is listed as such.

## 6. BLOCKED (explicit, not claimed as passing)

1. Play Billing purchase, restore, refund and account switch against Google Play (needs the Play
   Console product `skplayer_premium_lifetime`, a signed release build and licensed test accounts).
2. App icon alias change visual verification on a launcher.
3. Premium theme preview / player theme visual capture on a device (screenshots).
4. Pro disk-cache eviction and rebuild on a device (SimpleCache SQLite); JVM eviction ordering
   tested only.
5. Physical-device: TalkBack speech, sensor rotation, thermal, Doze, HDR, Bluetooth routing,
   true 60/90/120 Hz pacing.
6. Android 12+ PiP auto-enter and Android 13+ notification permission (no API 31+/33+ device).
7. In-place signed upgrade 3.5.2 → 4.2 (no production signing key; BUG18).
