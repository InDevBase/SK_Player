# Phase 3 — Engineering Feasibility, Preservation Architecture & Design System Specification

---

## 1. Complete Control-to-Code Feasibility Mapping

Every proposed screen and control across all 3 concepts maps directly to existing, verified SK Player 4.2 state and backend APIs — **zero new paid dependencies, zero breaking schema changes, zero rewrite of the Media3 engine**.

| Proposed UI Surface / Control | Existing State & Backend Binding | Feasibility & Required Adaptation |
|---|---|---|
| **Home — Continue Watching Hero** | `PlaybackHistory.snapshot()` (`data/PlaybackHistory.kt`) + `VideoRepository.loadVideos()` | **High (Low Risk).** Filter visible (non-hidden) videos with `pos > 5s` and `!completed`, sort by `lastPlayedAt` desc, show top 1–5 items. Zero storage schema change. |
| **Home — Folders Grid/List, Search, Sort, Hidden Folders** | `B2LibraryPolicy.visibleFolders/search/sortFolders()`, `HiddenFoldersStore`, `B2Files.rename/delete()` | **High.** Visual refresh of cards/chips; keep `FolderIdentity.key()` and scoped-storage consent launchers untouched. Fix `B2Sheet` pointer consumption (`UX-03`). |
| **Network — Stream URL, Recents, Favourites, StreamBoost Pro + Visual Cache Meter** | `StreamLibrary`, `StreamStore`, `StreamBoostPrefs`, `StreamBoostRuntime.applyStreamCacheLimit/clearStreamCache/currentCacheBytes()` | **High.** Move cache limit selector (`16 / 32 / 64 / 128 MiB` segmented chips) and Clear Cache from `ProInfoSheet` into Network's StreamBoost Pro card (while keeping shortcut link from Premium). All cache I/O stays on `StreamBoostRuntime.ioExecutor`. |
| **Appearance — Light/Dark/System + 8 Uniform Theme Cards + App Icon Picker** | `B2Prefs` (`theme_light`, `palette`), `B2Palettes`, `LauncherIcon.select/emerald()`, `PremiumEntitlement.isActive()` | **High.** Uniform fixed-height 2-column cards, rename user-facing `"B2 Blue"` → `"Ocean Blue"` (preserve `"b2_blue"` pref ID for 100% migration safety!), replace lock icon on previewed card with `"Preview"` pill, move App Icon picker here from `ProInfoSheet`, derive dark surfaces per palette so AMOLED/Gold never show blue-grey cards (`UX-08`). |
| **Unified Settings (App + Player Defaults)** | `B2SettingsScreens.kt` + `Player4Prefs` (`resumeEnabled`, `autoPlayNext`, `BackgroundPlayback`, `seekStepS`, `autoHideMs`, `keepScreenOn`, `orientationLock`, `preferSoftwareDecoder`) | **High.** Expose all persistent playback defaults cleanly in App Settings → Playback AND mirror the live session subset in the in-player Settings sheet, eliminating duplicate/contradictory rows (`UX-05`). |
| **Premium Management & Paywall Sheet** | `Premium.init/refresh/buy/query/acknowledge()` (Play Billing 8.3.0, `skplayer_ad_free_lifetime`), `EntitlementStore` (sealed cache), `PremiumTools` | **High.** Pure visual upgrade (feature showcase cards + honest price/restore states); zero changes to Play Billing product ID, sealed cache, refund revocation, or account-switch logic. |
| **Player Top Bar (Title, Metadata/Decoder Chip, PiP, Lock/More)** | `Player4State.clip`, `entries`, `decoderKind/decoderName`, `pipSupported`, `enterPip()`, `locked`, `toggleLock()` | **High.** Register every interactive control in `ChromeHitRegistry` (`registerHit`); clear registry on `LaunchedEffect(landscape, state.pipSupported, state.locked)`. |
| **Player Center Transport & Precision Scrubber** | `Player4State.isPlaying`, `togglePlay()`, `seekBy(±seekStepS)`, `previousClip()`, `nextClip()`, `positionMs`, `durationMs`, `bufferedMs`, `seekPreviewMs`, `showRemaining`, `toggleRemaining()` | **High.** Raise SeekBar touch row to `48 dp` (`UX-12`). Keep `SeekBar.kt` pointer-free (touch scrubbing owned exclusively by `PlayerGestures` `Mode.SEEK_ABS` + `resolveChromeTap`, TalkBack owned by `SeekBar` `setProgress`). |
| **Player Bottom Dock (Borderless Strip / Grouped Dock / Split Rail)** | `Player4State.activeAudioLangShort()`, `audioGroups`, `selectedSubtitle`, `speed`, `zoomMode`, `cycleFitFillZoom()`, `toggleManualOrientation(landscape)` | **High.** Reduce bottom clutter from 7 equal pills to 5–6 calm, hierarchically grouped actions with `>= 48 dp` touch targets and `PlayerChromePolicy` pure unit-testable layout policy. |
| **Unified Landscape Side Sheet & Portrait Bottom Sheet (`Audio \| Subs \| Decoder \| Settings`)** | `Player4State.audioGroups/selectAudio()`, `subtitleGroups/selectSubtitle()`, `subtitleSize/Color/Background/Raised`, `nudgeSubtitleOffset()`, `decoderName/audioDecoderName/setPreferSoftwareDecoder()`, `speed/applySpeed()`, `aspect/chooseAspect()`, `entries/playQueueItem()`, `loopMode/shuffle`, `abStartMs/abEndMs`, `AudioEnhance`/`StereoMode`, `SleepTimer` | **High.** Consolidate 21 scattered centered `DialogShell` boxes into a single theme-synced `PlayerSheetHost` (right-anchored translucent side sheet `320–360 dp` in landscape; rounded bottom sheet in portrait). Add `Player4Prefs` persistence for subtitle style (`UX-06`) and in-app delete confirmation (`UX-04`). Keep `PlayerSheetHost` stacked **above** the `playerGestures` overlay box. |
| **Gestures & Screen Lock** | `Modifier.playerGestures()`, `GestureClassifier`, `Player4State.hudBrightness/hudVolume/seekPreviewMs/doubleTapFlash/holdSpeed/hudZoom/locked/unlockChipVisible` | **High (Zero Gesture Logic Rewrite).** Keep `PlayerGestures.kt` and `GestureClassifier` 100% intact; upgrade only the visual HUD composables (`VerticalHud`, `SeekHud`, `DoubleTapFlashView`, `UnlockChip`). Fix `UnlockChip` duplicate TalkBack label (`UX-17`). |
| **Picture-in-Picture (PiP)** | `Player4Activity.enterPipNow/refreshAutoEnterPip/pipParams()`, `PipPolicy.chromeVisible()` | **High.** Preserve `pipActive` chrome hide and `mode=pinned` drawer/sheet dismissal. |

---

## 2. Preservation & Implementation Risk Matrix

| Critical System | Known Engineering Risk | Mandatory Preservation Guardrail |
|---|---|---|
| **Touch Handling Over `PlayerView`** | Adding `.clickable` to chrome controls under `playerGestures`, or placing sheets *under* `playerGestures`, breaks touch or double-fires taps. | `PlayerView` stays `useController=false, isClickable=false, isFocusable=false`. Chrome buttons use `ChromeHitRegistry` only. Sheets, `UnlockChip`, and confirmation dialogs MUST sit **above** the `playerGestures` box. |
| **Android 11 Inset Quirk** | Changing `FLAG_KEEP_SCREEN_ON` or `screenBrightness` resets `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`, swallowing subsequent swipes. | Preserve existing `WindowInsetsControllerCompat.systemBarsBehavior` re-assertion in `Player4Activity.kt:279` and `PlayerScreen.kt:154`. |
| **Video-Aware & Manual Orientation** | `Player4Activity` handles rotation via `configChanges` without recreation; stale layout coords can linger after rotation. | Preserve `Player4MediaPolicy.resolveOrientation()` priority (Settings lock → Manual rotate → Video aspect → Auto). Reset `hitRegistry` and `chromeTopPx` in `LaunchedEffect(landscape, ...)`. |
| **Multilingual Audio & Subtitle Persistence (Tamil)** | `onTracksChanged` fires with empty track lists before demux completes; marking restored prematurely reverts Tamil to English. | Do NOT alter `Player4State.prepareTrackRestoreForClip()`, `restoreSavedTracksIfNeeded()`, `resolveGroup()`, or `Player4MediaPolicy` SHA-256 keys (`aud_sel:<sha256>`, `sub_sel:<sha256>`). UI sheets simply call `state.selectAudio(choice)` / `state.selectSubtitle(choice)`. |
| **Engine Rebuild (Decoder Switch / Background Audio)** | Rebuilding the player with resume OFF can lose position/pause/queue/subtitles if snapshot order changes. | Preserve `captureRebuildSnapshotNow()` before `detach()`/`release()`, `EXTRA_REBUILD=true`, and `shouldReplaceIntentOnNewIntent()`. |
| **PlaybackHistory & 3.5.2 → 4.2.0 Migration** | Replacing synchronous `commit()` or removing `unpersistedUnifiedKeys` / `MIGRATION_TX_KEY` risks data loss on failed commits. | Zero changes to `PlaybackHistory.kt`, `ResumeMigration.kt`, `HistoryKeys`, or `HiddenFoldersStore`. Keep existing `B2Prefs` palette ID strings (`"b2_blue"`, etc.) unchanged even when updating display labels. |
| **StreamBoost Pro Cache Leases** | Concurrent `SimpleCache` instances throw `CacheException`; main-thread `StatFs`/eviction causes ANRs. | Zero changes to `CacheLeaseManager`, `LeaseOpenGuard`, or `StreamBoostRuntime.ioExecutor`. UI cache meter reads cached bytes asynchronously via existing flows/callbacks. |
| **Tablet Orientation Unlock (`MainActivity`)** | Removing `android:screenOrientation="portrait"` from `MainActivity` exposes `B2App` to configuration changes. | Gate behind `rememberSaveable` audit of `B2App` sheets, search query, and `IntentSender` launchers; verify on portrait & landscape emulators. |
| **Background Audio + EQ/Boost (`UX-21`)** | Creating a second `Equalizer` on the shared audio session throws or conflicts. | Either wire Sound Boost / EQ UI through `PlaybackEngineHolder`'s existing audio effect instance OR display an explicit, clean status explanation with one-tap toggle. |

---

## 3. Responsive Layout Specifications

| Breakpoint Class | Width Range | Home / Library Shell | Playback Portrait (`16:9` / `9:16`) | Playback Landscape | Panels & Sheets |
|---|---|---|---|---|---|
| **Compact Phone** | `< 380 dp` (e.g., `360×640 dp`, `320 dp` scaled) | Bottom nav bar (3 tabs, `64 dp` height); 2-column folder grid (`12 dp` gutter, `16 dp` outer margin); single-line Continue Watching hero. | `16:9`: Adaptive split-canvas theatre deck (`>=48 dp` controls, 5-icon lower bar). `9:16`: Minimal edge overlay. | Max **5** bottom utility actions (`Audio`, `Subs`, `Speed`, `Fit`, `Rotate` — Lock/PiP/More in top bar); `48 dp` hit zones; `>= 12 dp` safe cutout margins. | Portrait: Full-width bottom sheet (`maxHeight = 72%`). Landscape: Right-hand side sheet (`300 dp` width, `<= 52%` of width). |
| **Standard & Large Phone** | `380 – 599 dp` (e.g., `412×915 dp`) | Bottom nav bar; 2-column folder grid (`14 dp` gutter, `16 dp` outer margin); rich Continue Watching card with progress + quick Play. | Spacious split-canvas theatre deck with title, tappable status chips (`TA · 5.1`, `HW`), scrubber, 5-button transport, and quick-action bar. | Spacious edge chrome (`16 dp` horizontal safe inset + cutout padding); crisp center transport (`24 dp` gaps); bottom strip with generous negative space. | Portrait: Rounded bottom sheet (`maxHeight = 68%`). Landscape: Right-hand translucent side sheet (`340 dp` width). |
| **Tablet & Foldable Unfolded** | `>= 600 dp` (Medium `600–839 dp`, Expanded `>= 840 dp`) | Unlock `MainActivity` orientation! Left `NavigationRail` (`80 dp` wide); 3-column (600–839 dp) or 4-column (`>= 840 dp`) folder grid; centered `maxWidth = 720 dp` for Settings & Network forms. | Centered cinema stage with generous `48 dp` side margins; optional side queue rail when unfolded (`>= 720 dp`). | Wide cinema stage; `maxWidth = 760 dp` centered bottom dock or edge-aligned rails; generous `24 dp` margins. | Right-hand side sheet (`380 dp` width) in both portrait & landscape on tablets so the video never collapses behind a modal. |

---

## 4. Concrete Design System Specification

### 4.1 Color & Surface Tokens (Zero Hardcoded Navy!)
All screens (`B2App`, `PermissionScreen`, `PlayerScreen`, `PlayerSheetHost`, `AboutLegalDialog`) read exclusively from a single unified **`SKThemeTokens`** object derived from `(isDark, paletteId)`:

- **Dark Surface Ladder (Palette-Aware):**
  - *Ocean / Emerald / Sapphire / Violet / Amber:* `bg` (`#0B0F14` tinted subtly per palette), `surface1` (`+4%` lift), `surface2` (`+8%` lift), `borderHairline` (`10%` white).
  - *Midnight AMOLED:* `bg = #000000`, `surface1 = #0B0D10`, `surface2 = #14181E`, `borderHairline = #1F2630` (true black OLED canvas, zero blue-grey clash!).
  - *Obsidian Gold:* `bg = #100E0C`, `surface1 = #1A1714`, `surface2 = #25211C`, `borderHairline = #342E27` (warm charcoal matching champagne gold!).
- **Light Surface Ladder (First-Class Parity):**
  - `bg = #F8FAFC` (Alabaster), `surface1 = #FFFFFF`, `surface2 = #F1F5F9`, `borderHairline = #E2E8F0`, `textPrimary = #0F172A`, `textSecondary = #475569`.
  - Splash & window defaults (`res/values/themes.xml` vs `values-night/themes.xml`) split properly so Light mode launches with `#F8FAFC` and `windowLightStatusBar=true` (zero dark flash, `UX-16`).
- **Player Overlay Scrims & Sheets (Palette-Tinted):**
  - `scrimTop`: `bg.copy(alpha = 0.84f) → bg.copy(alpha = 0.44f) → Transparent`
  - `scrimBottom`: `Transparent → bg.copy(alpha = 0.52f) → bg.copy(alpha = 0.90f)`
  - `sideSheetSurface`: `surface1.copy(alpha = 0.92f)` with `1 dp` `borderHairline` edge
  - `accent`: Active palette primary (`#38BDF8` default Ocean Cyan; emerald/gold/sapphire/lavender when themed), paired with `onAccent` computed via WCAG contrast check (`>= 4.5:1`).

### 4.2 Typography Scale (System Sans + Tabular Numerals)
| Token | Size / Line-Height | Weight | Letter Spacing | Usage |
|---|---|---|---|---|
| `displayTitle` | `22 sp / 28 sp` | SemiBold (600) | `-0.2 sp` | App top bar brand title, Premium hero heading |
| `sectionTitle` | `17 sp / 22 sp` | SemiBold (600) | `0 sp` | Player video title (portrait), Sheet titles |
| `playerTitleLand` | `15 sp / 20 sp` | SemiBold (600) | `0.1 sp` | Player video title (landscape) |
| `rowTitle` | `15 sp / 20 sp` | Medium (500) | `0 sp` | Track rows, Settings rows, Folder titles |
| `body` | `13 sp / 18 sp` | Regular (400) | `0.1 sp` | Subtitles/descriptions, codec details |
| `microLabel` | `11 sp / 14 sp` | Medium (500) | `0.2 sp` | Bottom utility labels, section headers (uppercase `0.8 sp`) |
| `timecode` | `12 sp / 16 sp` | Medium (500) | `fontFeatureSettings = "tnum"` | SeekBar elapsed/total timestamps & Seek HUD (prevents jitter!) |

### 4.3 Spacing & Corner Radius Grid
- **Base grid:** `4 dp` micro-step, `8 dp` standard step (`4 / 8 / 12 / 16 / 20 / 24 dp`).
- **Screen horizontal margins:** `16 dp` (phone), `24 dp` (tablet), plus `WindowInsets.safeDrawing` (cutouts + status + nav bars).
- **Corner radii:** Small badge/chip `8 dp`; Card / List container `16 dp`; Bottom sheet top corners / Side sheet inner corners `20 dp`; Full pill / Hero button `CircleShape` (`50%`).

### 4.4 Iconography Standard
- **Single Unified Family:** Standardize **100% of the app (B2 + Player4)** on **`Icons.Rounded.*`** and **`Icons.AutoMirrored.Rounded.*`** for all directional glyphs (`ArrowBack`, `PlaylistPlay`, `VolumeUp`, `Sort`, `ViewList`, `KeyboardArrowRight`).
- **Optical Sizing:** Standard toolbar/row icon `22–24 dp`; compact utility icon `20 dp`; center transport hero icon `34 dp`; flanking transport icons `26 dp`.

### 4.5 Motion & Animation Standards
- **Chrome fade in/out:** `180 ms` FastOutSlowIn (`alpha`), no layout jump.
- **Side Sheet / Bottom Sheet enter:** `220 ms` EaseOutCubic slide + fade; **exit:** `160 ms` EaseInCubic.
- **Scrubber expand on touch:** `120 ms` track thickness (`3 dp → 5 dp`) and thumb radius (`6 dp → 9 dp`).
- **Gesture HUD fade-out:** `200 ms` fade after `650 ms` idle hold.
- **Reduced Motion:** Respect `Settings.Global.ANIMATOR_DURATION_SCALE == 0` automatically via Compose animation specs (instant state snaps when disabled).

### 4.6 Accessibility Standards (WCAG AA + TalkBack)
- **Touch targets:** Strictly **`>= 48 × 48 dp`** on every clickable/tappable control across Home, Network, Settings, Appearance, Premium, Player Chrome, SeekBar row (`48 dp`), and Sheets (`UX-12`).
- **Contrast:** Primary text `>= 7:1` on dark/light surfaces; secondary text & disabled states `>= 4.5:1`; active cyan/accent text over dark scrims `>= 4.5:1`.
- **Semantics:** Explicit `Role.Button`, `Role.RadioButton` + `selected`, `Role.Switch` + `toggleableState`, `heading()` on section/sheet titles, `liveRegion = LiveRegionMode.Polite` on toasts & billing feedback, merged key/value info rows, and zero duplicate announcements (`UnlockChip`).
- **Font Scaling:** Verified cleanly at `fontScale = 1.0×`, `1.15×`, and `1.3×` with `maxLines = 1` + `TextOverflow.Ellipsis` on horizontal bars and vertical scroll on all sheets.
