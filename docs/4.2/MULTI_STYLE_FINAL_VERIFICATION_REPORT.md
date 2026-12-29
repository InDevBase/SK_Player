# SK Player 4.2 — Multi-Style UI/UX Final Verification & Handoff Report

- **Branch:** `design/4.2-ux-sprint` (branched from `reconcile/4.2-ta-fixes` @ `040ad64`; PR #12 and `develop/4.2` untouched; nothing merged or released)
- **Verified Code Commit SHA:** `d5d2237a068a` (`d5d2237`)
- **Implementation Checkpoint Commits:**
  1. `1029eb7` — Design sprint audit, 3 concepts, 12 mockup boards & engineering roadmap
  2. `09484c2` — Shared multi-style player architecture, all 3 player styles, unified side/bottom sheets, theme/safety/accessibility fixes
  3. `fdf09a1` — Settings → Appearance Player Style selector & live free previews, whole-app UX consistency (Home, Library, Network, Settings, Premium), expanded Robolectric render suite & 3-style emulator QA
  4. `d5d2237` — Pre-layout `ChromeHitRegistry` fix on runtime style switches, side-sheet visual QA polish (friendly codec/subtitle labels, capitalized decoder labels, tighter 4-tab layout), and 3-style emulator entitlement harness fix
- **CircleCI Pipeline Evidence (Free Tier):** Pipeline #8 (`id=96e57ef3-1407-495a-996c-7aa5f93f2ead`)
  - **Job #13 `build-and-unit-test`:** **PASS**
  - **Job #14 `emulator-qa` (Android 14 / API 34 KVM x86_64):** **PASS (135/135 assertions, 0 FAIL, 0 FATAL/FGS/CacheException across 55,157 logcat lines)**

---

## 1. Deliverable Artifacts

| Artifact | Path | Size | SHA-256 |
|---|---|---|---|
| **Preview APK (installable, debug-signed)** | `artifacts/4.2/preview-3styles/sk-player-4.2-3styles-preview.apk` (also `.circleci-artifacts/d5d2237/artifacts/job-13/apks/app-preview.apk`) | 27 MB | `545793c3ea3f53f2c357b389b24f011d70f71eabc35e061a647fc3f2ca0d7bb3` |
| **Release Unsigned APK (16 KB ELF + zipalign verified)** | `.circleci-artifacts/d5d2237/artifacts/job-13/apks/app-release-unsigned.apk` | 8.0 MB | `e270de4b1dd5bd9164b9402e3c666464b7734f2d0db40ee6e52cc416a3e3c442` |
| **Android 14 Emulator Screenshots (24 captures)** | `.circleci-artifacts/d5d2237/artifacts/job-14/emulator-qa/screenshots/` | 4.4 MB | Verified visually |
| **Robolectric Native Renders (21 captures)** | `.circleci-artifacts/d5d2237/artifacts/job-13/native-renders/` | — | Verified visually |
| **Full Emulator QA Report** | `.circleci-artifacts/d5d2237/artifacts/job-14/emulator-qa/emulator-4.2-report.txt` | 79 KB | 135 PASS / 0 FAIL |
| **Full-Run Emulator Logcat** | `.circleci-artifacts/d5d2237/artifacts/job-14/emulator-qa/full-logcat.txt` | 55,157 lines | 0 FATAL / 0 FGS / 0 CacheException |
| **Architecture & Traceability Plan** | `docs/4.2/PLAYER_STYLES_ARCHITECTURE_PLAN.md` | — | Committed in `09484c2` |

---

## 2. Significant Architectural Changes

### 2.1 Single Shared Playback Engine, State Owner & Gesture System
All three player styles render over **one** `PlayerView`, **one** `Media3Backend`, **one** `Player4State`, **one** `PlayerGestures` / `GestureClassifier` pipeline, **one** `ChromeHitRegistry`, and **one** `monetization.Premium` entitlement source (`skplayer_ad_free_lifetime` — no new billing products or subscriptions):

- **`PlayerStyle.kt`** — Defines `PlayerStyle` (`CINEMATIC_MINIMAL`, `PREMIUM_MODERN`, `POWER_PLAYER`), pure entitlement resolution (`resolvePlayerStyle`, `accessiblePlayerStyle`, `canPersistPlayerStyle`), and `PlayerResponsivePolicy` (compact phone / standard phone / tablet + 16:9 portrait unobstructed stage calculations).
- **`B2Prefs.kt`** — Persists `playerStyleId` (`cinematic_minimal` default) with `savePlayerStyleIfAllowed(style, isPremium)` enforcing that free users can never persist a Premium style.
- **`Player4Activity.kt`** — Adds `EXTRA_PREVIEW_STYLE` and `intentForPreview(...)` so free users can try Premium Modern or Professional Power Player live in the player without persisting or unlocking Premium. On entitlement expiry/revocation, `resolvePlayerStyle(...)` immediately falls back to `Cinematic Minimal` while leaving `PlaybackHistory`, `ResumeMigration`, Tamil/multilingual audio tracks, and subtitle settings untouched.
- **`PlayerScreen.kt`** — Dispatches chrome cleanly by `Player4Palette.activeStyle` while sharing the video stage, subtitle padding calculation, gesture HUDs, lock screen, and responsive sheet container. Uses synchronous composition-time `remember(landscape, state.pipSupported, state.locked, activeStyle) { state.hitRegistry.clear() }` (fixed in `d5d2237`) so runtime style transitions never leave stale or wiped touch hit boxes.
- **`ChromeTap.kt` & `PlayerChromeShared.kt`** — Upgraded `ChromeHitRegistry` to support multi-slot registration (`slotKey`) across all three styles and consolidated shared 48 dp icon actions, tabular-numeral `SharedTimelineRow`, `StylePreviewBadge`, style-adaptive `PlayerGestureHuds`, and TalkBack-accessible `StyledUnlockChip` (`UX-17`).
- **`PlayerStyleMinimal.kt`, `PlayerStyleModern.kt`, `PlayerStylePower.kt`** — Pure presentation composables:
  - **Style 1 — Cinematic Minimal (Free / Default):** Restraint-first gradient scrims, centered 10s / Play-Pause / 10s transport, tabular scrubber, clean 5-slot bottom dock (`Audio`, `Subs`, `Speed`, `Aspect`, `Rotate`).
  - **Style 2 — Premium Modern (Premium):** Floating translucent "Aurora Glass" islands (`glassFill` / `glassBorder` derived from active theme accent) with compact top capsules, glass transport, and unified bottom dock.
  - **Style 3 — Professional Power Player (Premium):** "Studio Pro Deck" with tappable telemetry chips (`TA · 1.0`, `HW · 720p`) in landscape and a Split-Ergonomic Portrait Deck (`2×3` quick-action tile grid below the unobstructed 16:9 video stage).

### 2.2 Unified Translucent Side Sheets & Whole-App UX Consistency
- **`Dialogs.kt` & `PlayerDialogsExtra.kt`** — Replaced opaque centered `340 dp` boxes with responsive `DialogShell` (right-hand side sheet in landscape/tablets, rounded bottom sheet in portrait). Grouped related controls cleanly with tabbed `Audio | Subs | Decoder | Settings` and `Speed | Aspect | Queue` headers, human-friendly codec/subtitle labels (`AAC`, `Dolby`, `SRT`, `VTT`, `ASS`, `Hardware`), `ConfirmDeleteDialog` (`UX-04`), and `RenameDialog` with Cancel + inline validation (`UX-05`).
- **`B2Theme.kt` & `Theme.kt`** — Added palette-aware dark surface ladders (`UX-08`) so AMOLED stays true `#000000`, Obsidian Gold uses warm obsidian surfaces, Sapphire uses deep navy, and Signature uses violet-charcoal; refined Light mode surfaces (`#F8FAFC`); renamed display label `"B2 Blue"` → `"Ocean Blue"` (`"Default"`) without changing persisted pref key `"b2"`.
- **Settings → Appearance (`B2AppearanceScreen.kt`)** — Added the **Player Style** selector with miniature visual cards for all 3 styles, free preview banner, `"Try in Player"` live preview launch, and App Icon picker (`UX-26`).
- **Home, Library, Settings, Network & Premium** — Added **Continue Watching** horizontal strip (`B2LibraryPolicy.continueWatching` / `selectContinueWatchingIds`), unobstructed folder cards, unified Settings → Playback defaults (persisted subtitle styling `UX-06`, seek step, decoder, auto-resume), StreamBoost Pro visual disk cache meter with truthful `16 / 32 / 64 MiB` chips + Clear Cache, and upgraded `ProInfoSheet` 2×2 benefit grid.
- **System & Accessibility** — Unlocked `MainActivity` orientation for tablets/foldables (`UX-11`), themed `PermissionScreen` (`UX-15`), added Light system launch theme (`UX-16`), enforced pointer consumption on `B2Sheet` (`UX-03`), 48 dp touch targets (`UX-12`), and `AutoMirrored` icons (`UX-18`).

---

## 3. Before / After Visual Comparison

| Area | Before (`040ad64` Audit Baseline) | After (`d5d2237` Verified Captures) | Key UX Defects Resolved |
|---|---|---|---|
| **Player Landscape (Style 1 — Cinematic Minimal)** | `docs/4.2/design-sprint/audit-evidence/02-current-player-landscape.png` — Dense 6-button bar, boxy scrims, raw metadata | `.circleci-artifacts/d5d2237/artifacts/job-14/emulator-qa/screenshots/04b-style1-minimal-landscape-tamil.png` — Clean gradient vignette, `720p · H.264 · HW`, `HW` pill, centered 10s/Play/10s, 5-slot dock (`Audio · Tamil` accent highlight) | `UX-01`, `UX-02`, `UX-12`, `UX-20` |
| **Player Portrait (Style 1 — 16:9)** | `03-current-player-portrait.png` — Tight controls crowding 16:9 frame | `04b2-style1-minimal-portrait-16x9.png` & `02c-player-portrait-ui.png` — Unobstructed 16:9 video stage above clean bottom transport deck | `UX-02`, `UX-12`, `UX-21` |
| **Style 2 — Premium Modern (Free Preview & Active)** | *Not available previously* | `04f-style2-modern-free-preview.png`, `04g-style2-modern-landscape.png`, `04h-style2-modern-portrait.png` — Floating Aurora Glass capsules & dock; free preview shows transient badge + Unlock CTA without granting Premium | New Concept 2 + entitlement boundary |
| **Style 3 — Professional Power Player** | *Not available previously* | `04j-style3-power-landscape.png`, `04k-style3-power-portrait-deck.png` — Tappable `TA · 1.0` & `HW · 720p` telemetry pills, split rail in landscape, ergonomic `2×3` portrait control deck | New Concept 3 + portrait ergonomics |
| **Audio / Subtitle / Decoder Sheets** | `04-current-dialog-audio.png`, `05-current-dialog-decoder.png` — Opaque centered `340 dp` popups hiding video, raw MIME strings (`MP4A-LATM`, `X-MEDIA3-CUES`) | `04i-style2-modern-sheet-audio.png`, `04l-style3-power-sheet-decoder.png`, `04e-dialog-subtitle-off.png` — Translucent right side sheet (landscape) / bottom sheet (portrait), 4-tab switcher, `"Saved for this video · Mono · AAC"`, `"Hardware · Recommended for battery & 4K"` | `UX-06`, `UX-07`, `UX-22`, `UX-23` |
| **Player Tools Drawer & Utility Sheets** | `06-current-player-drawer.png` — Dense dark panel | `05-player-drawer.png`, `06-dialog-sound-boost.png`, `07-dialog-subtitle-style.png`, `08-dialog-stereo-mode.png` — Unified translucent rounded sheets with clear section headers, truthful `LoudnessEnhancer` session readout, persisted subtitle styling | `UX-06`, `UX-12`, `UX-19` |
| **Settings → Appearance & Themes** | `08-current-appearance-light.png`, `09-current-appearance-amoled.png` — Shared slate dark surfaces across palettes, no player style selector, `"B2 Blue"` internal name | Job #13 renders `appearance-style-minimal.png`, `appearance-style-modern-preview.png`, `appearance-style-power-active.png`, `appearance-b2.png`, `appearance-amoled.png` — Live miniature style cards, free preview banner, palette-aware dark surfaces, `"Ocean Blue"`, App Icon picker | `UX-08`, `UX-10`, `UX-16`, `UX-26` |
| **Network & StreamBoost Pro** | `10-current-network-free.png` — Minimal text cache toggle | Job #13 renders `network-free.png`, `network-premium.png` — Visual disk cache meter bar, `16 / 32 / 64 MiB` limit chips, Clear Cache button | `UX-27` |
| **Settings → Playback & Premium Sheet** | `11-current-settings-playback.png`, `12-current-premium-free.png` | Job #13 renders `playback.png`, `premium-b2.png`, `premium-signature.png` — Unified Playback defaults, 2×2 Premium benefit grid | `UX-09`, `UX-13`, `UX-28` |

---

## 4. Complete Regression Matrix (Phase 4)

Statuses strictly distinguish verified automated evidence from items requiring physical hardware, Play Billing sandbox, or production signing.

| Domain / Requirement | Status | Evidence & Exact Scope Verified |
|---|---|---|
| **JVM Unit & Policy Suites (Preview & Release)** | **PASS** | `./gradlew :app:testReleaseUnitTest` (**488 tests, 0 failures, 0 ignored**) + `:app:testPreviewUnitTest` (**488 tests, 0 failures, 0 ignored**); includes `PlayerStylePolicyTest`, `StreamBoost*Test`, `ResumeMigrationTest`, `TraceabilityReconciliationTest` |
| **Android Release Lint & Manifest Gates** | **PASS** | `:app:lintRelease` (**0 errors**, 31 pre-existing warnings); `tools/check_42_manifest.py` (**3/3 manifests PASS**); 16 KB ELF + native allow-list + `zipalign -P 16` PASS in Job #13 |
| **Robolectric Native Screen Renders** | **PASS** | 21 PNGs rendered via `tools/render/PremiumRenderTest.kt` + `PremiumHostTest` (3/3 PASS) covering all 3 styles in Appearance, all themes (Light/AMOLED/Gold/Sapphire/Signature), Home, Library, Network, Playback, Settings, Premium |
| **Local & Network (HTTP/HLS) Playback** | **PASS** | Job #14 Android 14 emulator: local MP4 1280×720 (`120s`), 640×360 (`40s`), portrait 720×1280 (`20s`), 2-track EN/TA (`180s`), plus local HTTP/HLS VOD (`SK42_Hls.m3u8`, `SK42_Clip2.mp4`, `SK42_Big20M.mp4` 22.35 MiB) — all error-free (`err=-`) |
| **Style 1 (Cinematic Minimal) Independent QA** | **PASS** | Job #14: default free style (`style=cinematic_minimal stylePreview=false`), portrait & landscape renders, real touch Play/Pause (`playBtn=360,1062` & `640,360`), gestures, rotation, dialogs, drawer, lock, PiP |
| **Style 2 (Premium Modern) Independent QA** | **PASS** | Job #14: free user transient preview (`style=premium_modern stylePreview=true`), Premium active (`stylePreview=false`), real touch Play/Pause (`playing=true -> false -> true`), portrait & landscape renders, translucent Audio side sheet, Tamil track preserved |
| **Style 3 (Professional Power Player) Independent QA** | **PASS** | Job #14: Premium active (`style=power_player stylePreview=false`), real touch Play/Pause (`playing=true -> false -> true`), landscape telemetry bar (`TA · 1.0`, `HW · 720p`), portrait `2×3` Split-Ergonomic Deck, Decoder side sheet, HTTP/HLS playback |
| **Entitlement Expiry Fallback** | **PASS** | Job #14 + `PlayerStylePolicyTest`: clearing Premium entitlement after selecting `power_player` cleanly falls back to `cinematic_minimal` (`stylePreview=false`) while preserving `audLang=ta`, `subOff=true`, and resume position (`35572 ms >= 18000 ms`) |
| **Orientation, Auto-Rotate & Repeated Rotation** | **PASS** | Job #14: landscape video auto-orients to landscape (`1`), portrait video auto-orients to portrait (`0`), repeated manual rotate preserves playing state, audio, subtitles, and monotonic playback position without restart |
| **Gestures (Tap, Swipe Seek, Brightness, Volume, Lock)** | **PASS** | Job #14 real `input tap`/`input swipe`: chrome toggle, Play/Pause, horizontal swipe seek (`+28.6s` without popping chrome), left brightness swipe (`21 -> 81`), right volume swipe (`0 -> 48`), lock/unlock (`playBtn=none` when locked); `GestureClassifierTest` covers double-tap, pinch zoom, multi-touch cancel |
| **Multilingual Audio (Tamil Persistence)** | **PASS** | Job #14: EN (`en`) → Tamil (`ta`) + `subOff=true` preserved across rotation, `swdec:on` rebuild, `swdec:off` rebuild, process kill & cold reopen, Style 2 & Style 3 switches, and Premium expiry fallback |
| **Subtitles (External SRT, Timing, Styling, Lift)** | **PASS** | Job #14: sidecar SRT attached (`tracks=text=1`), `subraise` lifts cue above chrome (`pad=0.327 -> 0.394`), subtitle-off persisted, Subtitle Style dialog verified + persisted via `Player4Prefs` |
| **HW / SW Decoder Switching & Truthful Reporting** | **PASS** | Job #14: reports actual codec (`c2.goldfish.h264.decoder` / `kind=hardware` ↔ `c2.android.avc.decoder` / `kind=software`, `audDec=c2.android.aac.decoder`), preserves position with resume OFF, queue, subtitle, and Tamil audio |
| **Queue, Seek Step, Resume, Fit/Fill/Stretch, Speed/Tools** | **PASS** | Job #14: 2-item queue next/prev (`0/2 -> 1/2 -> 0/2`), `FIT -> CROP -> STRETCH -> FIT`, `seekStep=30`, SoundBoost (`session=225`), Stereo mode, Player Tools drawer (Speed, A-B Repeat, Loop, Shuffle, Sleep Timer) |
| **Background Playback & PiP** | **PASS** | Job #14: `bg:on` (`owner=process`) and `bg:off` (`owner=screen`) preserve paused/playing state, queue, subtitles, and exact position (`45111 ms`) with resume OFF; real Android 14 PiP (`mode=pinned Rect(294,652-688,874)`) closes open drawer/dialogs and resumes smoothly on fullscreen restore |
| **StreamBoost Pro Cache Population, Eviction & Clear** | **PASS** | Job #14: real HTTP/HLS populated `24,161,363 B` (>16 MiB), `cachelimit:16` evicted `11,209,606 B` leaving `12,951,757 B` (`<= 16 MiB`), existing runtime acquired replacement `SimpleCache gen=2` caching `592,662 B`, and `cacheclear` cleanly zeroed to `bytes=0` with 0 `CacheException` |
| **Account, Database & Resume Migration** | **PASS (JVM)** | Existing migration & history suites pass in 488-test suite; production-signed `3.5.2 -> 4.2.0` in-place upgrade remains **PENDING** release keystore |
| **Offline Behavior, Process-Death & Rapid Config** | **PARTIAL** | Cold restart (`am force-stop`) recovery verified in Job #14 + unit tests; physical low-RAM process-kill & airplane-mode transitions **PENDING** physical device |
| **Accessibility, Large Font, RTL, Cutouts, Compact/Tablet** | **PARTIAL** | Code-level fixes verified (`AutoMirrored` icons, 48 dp touch targets, TalkBack semantics on lock chip, `PlayerResponsivePolicy` tested in `PlayerStylePolicyTest`, `MainActivity` orientation unlocked); live TalkBack traversal, 200% font scale, Arabic/Hebrew RTL locale, and notched physical display checks **PENDING** physical device |
| **Play Billing Purchase, Restore & Refund** | **PENDING** | Existing Play Billing integration (`skplayer_ad_free_lifetime`) preserved untouched; live purchase/restore/refund flows require Google Play Billing Sandbox + licensed tester account on a physical device |
| **Hardware Media Codecs, Bluetooth/Audio Focus, Battery/Thermal** | **PENDING** | Emulator uses `c2.goldfish.h264.decoder` and virtual audio; real 4K/HEVC/HDR hardware decoding, Bluetooth A2DP/headset unplug pause, phone-call audio focus interruption, and low-end device 60 fps thermal profiling require physical Android devices |

---

## 5. Recorded Emulator Performance & Sync Telemetry (Android 14 KVM)

Measured directly from `SKSTATE` logs in Job #14 (`emulator-4.2-report.txt`, 720×1280 @ 320 dpi x86_64 KVM emulator — *not* claimed as physical low-end ARM device benchmarks):

- **Local 720p H.264 HW (`c2.goldfish.h264.decoder` + `c2.android.aac.decoder`):**
  - Sustained playback across 1,858 rendered frames (`sbFrames=1858`, `sbDrops=13`, 0.7% frame drop on virtual GPU), `sbRebuf=0` steady-state, mean A/V sync offset `sbSyncAvgMs=-18 ms` (well within ±45 ms broadcast sync tolerance), `sbBuf=50–95 s` read-ahead.
- **Style 2 & Style 3 Active Chrome (720p H.264 HW):**
  - Style 2 (`premium_modern`): `sbFrames=239`, `sbSyncAvgMs=-21 ms`, `sbRebuf=0`.
  - Style 3 (`power_player`): `sbFrames=892`, `sbSyncAvgMs=-21 ms`, `sbRebuf=0`.
- **Software Decoder Fallback (`c2.android.avc.decoder` on 720p):**
  - Functionally verified (`playing=true`, audio/subtitles/position preserved); expected higher software-decode drops on headless virtual CPU (`sbDrops=61–80`), confirming why `Hardware` remains default and labeled `"Recommended for battery & 4K"`.
- **HTTP/HLS StreamBoost Pro (`SK42_Hls.m3u8` + `SK42_Clip2.mp4`):**
  - `sbRebuf=0`, `sbBufTarget=90000 ms`, `sbCacheBytes=24,161,363 B` → evicted to `12,951,757 B` (`freed=11,209,606 B`), replacement `SimpleCache gen=2` active (`sbFrames=219`, `sbDrops=1`, `sbSyncAvgMs=-12 ms`).
- **Stability:** **0 `FATAL EXCEPTION`**, **0 `ForegroundService` timeout**, **0 `CacheException`** across **55,157 logcat lines**.

---

## 6. Known Minor Limitations & Physical-Device Release Blockers

1. **Physical Device Hardware QA (Release Blocker):** Validate 4K/HEVC/HDR hardware decoding, Bluetooth disconnect pause, incoming phone call audio focus, pinch-to-zoom ergonomics, 200% font scaling, RTL layout mirroring, notch/punch-hole display cutouts, and low-end ARM phone frame pacing (e.g., 3–4 GB RAM Android 10–14) on real devices using `sk-player-4.2-3styles-preview.apk`.
2. **Google Play Billing Sandbox Verification (Release Blocker):** Verify live purchase, restore, and refund/revocation of `skplayer_ad_free_lifetime` on Play Internal Testing track to confirm real-world entitlement transition → `Cinematic Minimal` fallback.
3. **Production-Signed `3.5.2 → 4.2.0` In-Place Upgrade (Release Blocker):** Sign release bundle with the owner's production keystore and verify upgrade over Play Store `3.5.2` preserves Room/SharedPreferences resume history, Tamil audio selections, and Premium entitlement.
4. **Emulator-Only Artifact Note:** Real-time Backdrop/RenderEffect blur in Compose is intentionally approximated with palette-derived translucent scrims (`glassFill` / `glassBorder`) rather than GPU-heavy live video-surface blur so low-end Android devices keep smooth playback without SurfaceView compositing artifacts.

---

## 7. Release Gate Status

- **PR #12 (`reconcile/4.2-ta-fixes` → `develop/4.2`):** Untouched.
- **Branch `design/4.2-ux-sprint`:** Ready for owner review and preview APK testing on physical devices.
- **Merge / Play Store Release:** **HELD** pending explicit owner approval and physical-device / Play Billing sign-off.
