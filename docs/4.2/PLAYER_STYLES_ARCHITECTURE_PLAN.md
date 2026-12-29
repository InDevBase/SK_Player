# SK Player 4.2 — Multi-Style Presentation Architecture & Feature Traceability Plan

**Branch:** `design/4.2-ux-sprint` (based on `reconcile/4.2-ta-fixes` @ `040ad64`)
**Approved Product Strategy:**
- **Concept 1 — Cinematic Minimal (`cinematic_minimal`)**: Free & default.
- **Concept 2 — Premium Modern (`premium_modern`)**: Premium exclusive (free users can preview).
- **Concept 3 — Professional Power Player (`power_player`)**: Premium exclusive (free users can preview).

---

## 1. Single-Owner Shared Architecture (Zero Duplication)

All three styles are pure presentation skins over ONE shared runtime core:

| Layer | Single Owner | Shared Across All 3 Styles |
|---|---|---|
| **Playback Engine** | `playback.Media3Backend` + `PlaybackEngineHolder` | Yes — Media3 ExoPlayer, HW/SW `DecoderSelectorFactory`, `AdaptiveLoadControl`, `StreamBoostRuntime`, `PlaybackService`, `Player4NotificationService`. |
| **Playback State** | `ui.player4.Player4State` | Yes — queue, position/duration, Tamil/multilingual track restore (`aud_sel:<sha256>`, `sub_sel:<sha256>`), decoder readback, A-B repeat, sleep timer, audio FX, zoom/pan, orientation, lock, PiP. |
| **Gesture Engine** | `ui.player4.PlayerGestures` + `GestureClassifier` | Yes — single `Modifier.playerGestures(...)` layer; brightness, volume, horizontal seek, SeekBar scrub, double-tap skip, hold-to-speed, pinch zoom, clamped pan, lock lockout. |
| **Touch Hit-Testing** | `ui.player4.ChromeHitRegistry` + `resolveChromeTap` | Yes — every style's chrome controls register exact root bounds via `registerHit(hitRegistry, ChromeActionId)`. |
| **Preferences & Migration** | `B2Prefs` + `Player4Prefs` + `PlaybackHistory` | Yes — `B2Prefs.playerStyleId` stores style ID (`cinematic_minimal` default); `Player4Prefs` persists subtitle styling (`UX-06`); existing `PlaybackHistory` & `ResumeMigration` untouched. |
| **Premium Entitlement** | `monetization.Premium` + `playback.PremiumEntitlement` | Yes — single lifetime Play Billing product (`skplayer_ad_free_lifetime`). `accessiblePlayerStyle(savedId, premiumActive)` falls back immediately to `CINEMATIC_MINIMAL` on expiry/revocation without erasing user data. |
| **Theme & Surface Tokens** | `ui.b2.B2Theme` (`b2Colors`) + `ui.player4.Player4Palette` | Yes — palette-aware dark & light surfaces across all 8 palettes (fixing `UX-08` hardcoded navy scrims/glass and AMOLED/Gold card tinting). |
| **Panels & Sheets** | `ui.player4.PlayerSheetHost` (`Dialogs.kt` / `PlayerSheets.kt`) | Yes — right-anchored translucent side sheets in landscape & tablets (`300–360 dp`), rounded bottom sheets in portrait (`maxHeight 72%`), styled per active `PlayerStyle`, stacked above `playerGestures`. |

---

## 2. Feature-to-UI Traceability Matrix

| Existing Feature / Requirement | Cinematic Minimal (Free) | Premium Modern (Premium) | Professional Power Player (Premium) |
|---|---|---|---|
| **Back / Exit to Library** | Top-left borderless `ArrowBack` | Left top glass capsule `ArrowBack` | Editorial top-left `ArrowBack` |
| **Title & Queue Position** | Top-left title + `1080p · HEVC · HW` subtitle | Left glass capsule title + `1 / N` | Top-left title + tappable `TA · 5.1` & `HW · 1080p` chips |
| **Truthful Decoder Switch (HW/SW)** | Tappable `HW/SW` metadata chip → Decoder tab | Right glass capsule `HW/SW` pill → Decoder sheet | Tappable `HW · 1080p` chip → Decoder spec inspector |
| **Picture-in-Picture (PiP)** | Top-right `PiP` icon (only when `pipSupported`) | Right glass capsule `PiP` icon | Top-right `PiP` icon |
| **Screen Lock / Unlock** | Top-right `Lock` + minimal bottom-left `Unlock` pill | Bottom glass dock Cluster 1 `Lock` + frosted `Unlock Screen` | Split bottom rail Left `Lock` + matte `Unlock` pill |
| **Transport (Prev/Rew/Play/Fwd/Next)** | Weightless center icons (`-step`, `Play/Pause`, `+step`, flanking queue nav) | Frosted glass center circles with accent Play/Pause halo | Matte circular center deck + portrait split-deck transport |
| **Precision SeekBar + Timestamps** | 48 dp touch row, tabular numerals, expanding cyan track | 48 dp touch row inside floating bottom glass dock | 48 dp touch row with floating scrub timecode bubble |
| **Multilingual Audio (Tamil persisted)** | Bottom strip `Audio · Tamil` → Audio tab (`Saved for this video`) | Bottom dock Cluster 2 highlighted `Tamil` pill → Glass Audio card | Top `TA · 5.1` chip & right rail `Audio` → Audio tab + inline Sound Boost |
| **Subtitles (Tracks, Style, Timing)** | Bottom strip `Subs · Off` → Unified Subs tab (tracks + persisted style + timing) | Bottom dock Cluster 2 `Subs` → Glass Subs sheet | Right rail `Subs` → Subs tab with Typography, Lift & Timing |
| **Playback Speed & A-B Repeat** | Bottom strip `1.0×` → Speed/Aspect/A-B sheet | Bottom dock Cluster 1 `1×` → Speed/Aspect sheet | Left rail `1.0×` → Speed + inline `Set A / Set B / Clear` inspector |
| **Fit / Fill / Stretch & Aspect Ratio** | Bottom strip `Fit` (cycle) + Aspect tab | Bottom dock Cluster 3 `Fit` + Aspect sheet | Left rail `Fit` + Aspect/Zoom inspector |
| **Manual Rotate (Portrait ↔ Landscape)** | Bottom strip `Rotate` (respects lock) | Bottom dock Cluster 3 `Rotate` | Right rail `Rotate` + Portrait `2×3` tile |
| **Playlist / Queue + Loop / Shuffle** | Overflow / Top / Queue tab with Loop & Shuffle controls | Bottom dock Cluster 3 `Queue` → Glass Queue sheet | Top-right `Queue` icon → Queue inspector with Loop/Shuffle & codec info |
| **Gesture HUDs (Brightness/Volume/Seek/2×/Zoom)** | Whisper-thin edge rails & top delta badge | Glowing frosted glass pills & radial double-tap ripple | Graduated tick-mark telemetry gauges & top timecode + `2× Hold` |
| **Portrait 16:9 vs 9:16 Adaptation** | 16:9 calm lower theatre canvas; 9:16 edge overlay | 16:9 sculpted two-tier glass thumb card; 9:16 floating overlay | 16:9 Split-Ergonomic Portrait Deck (`2×3` tile grid); 9:16 edge overlay |
| **Delete File Safety (`UX-04`)** | In-app `ConfirmDelete` sheet before MediaStore delete | Same shared `ConfirmDelete` sheet | Same shared `ConfirmDelete` sheet |
| **StreamBoost Pro Cache Controls (`UX-10`)** | Moved into Network tab with live usage bar + `16 / 32 / 64 MiB` chips + Clear | Same shared Network tab | Same shared Network tab |
| **Appearance Style Selector & Free Preview** | Settings → Appearance: live mini-cards for all 3 styles, free preview banner + transient `"Try in Player"` preview without entitlement grant | Persisted when Premium active; auto-falls back to Cinematic Minimal on expiry | Persisted when Premium active; auto-falls back to Cinematic Minimal on expiry |

---

## 3. Audit Defect Resolution Map (`UX-01` through `UX-28`)

- **Critical (`UX-01..UX-04`)**: Replace 7-pill wall with 3 hierarchical styles; replace `340 dp` centered dialogs with responsive side/bottom `PlayerSheetHost`; fix `B2Sheet` scrim click fall-through; add `ConfirmDelete` sheet in player.
- **High (`UX-05..UX-12`)**: Unify Playback settings in App Settings; persist subtitle style in `Player4Prefs`; clean overflow menu (no dead stubs/duplicates); palette-aware dark surfaces & scrims; uniform-height Appearance cards with clean labels (`"Ocean Blue"`, `"Default"`) + App Icon picker; upgraded Premium sheet & Network StreamBoost cache meter; tablet orientation unlock (`MainActivity` responsive audit); `>= 48 dp` minimum touch targets everywhere.
- **Medium/Low (`UX-13..UX-28`)**: Continue Watching hero on Home; refined folder cards; adaptive portrait layout; themed `PermissionScreen` & Light launch theme XML; full TalkBack semantics + fixed `UnlockChip` announcement; `Icons.AutoMirrored.Rounded.*` unification; tighter Network empty states; unified Media Info; centered Speed chips; Rename dialog Cancel + inline error; remove redundant folder subheader; fix error icon & `effectiveLight` subtitle.
