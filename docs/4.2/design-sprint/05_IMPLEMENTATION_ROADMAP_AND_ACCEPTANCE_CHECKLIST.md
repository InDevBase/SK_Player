# Phase 4 — Prioritized Implementation Roadmap & Acceptance Checklist

> [!IMPORTANT]
> **Execution Gate:** Do **NOT** begin Phase A implementation until the owner explicitly approves a design concept (Concept 1, Concept 2, Concept 3, or the Recommended Hybrid). All code work, once approved, must run on a dedicated branch without modifying `develop/4.2`, without merging PR #12 prematurely, and without releasing.

---

## 1. Prioritized Implementation Roadmap (Zero-Regression Phased Rollout)

### Phase A — Design System Foundation & Critical Safety Fixes (Est. 1–2 sessions)
*Zero visual layout risk to the playback engine; fixes the highest-impact structural bugs first.*
1. Introduce unified palette-aware `SKThemeTokens` (eliminating hardcoded navy glass/scrims in `PlayerScreen.kt` & blue-grey surfaces on AMOLED/Obsidian Gold in `B2Theme.kt` — fixes **UX-08**).
2. Split `res/values/themes.xml` vs `values-night/themes.xml` to remove Light-mode launch flash (**UX-16**), and theme `PermissionScreen` + route pre-permission network link to B2 Network (**UX-15**).
3. Fix `B2Sheet` scrim fall-through pointer bug (**UX-03**).
4. Add in-app confirmation sheet for player `Delete` action (**UX-04**).
5. Enforce `>= 48 dp` minimum touch targets across `B2Button`, `B2TextButton`, `B2VideoRow`, search chips, and `SeekBar` row (**UX-12**), and migrate directional icons to `Icons.AutoMirrored.Rounded.*` (**UX-18**).

### Phase B — Playback Chrome Overhaul (Approved Concept) (Est. 2–3 sessions)
*Delivers the headline transformation the owner requested while preserving 100% of verified playback behavior.*
1. Rebuild `PlayerScreen.kt` Top Bar, Center Transport Deck, `48 dp` Precision Scrubber (with tabular numerals), and Bottom Dock per the approved concept (eliminating the 7-pill bottom wall — **UX-01**).
2. Implement adaptive Portrait layout (split-ergonomic theatre deck for `16:9` videos; clean translucent overlay for `9:16` videos — **UX-14**).
3. Upgrade Gesture HUDs (`VerticalHud`, `SeekHud`, `DoubleTapFlashView`, `UnlockChip`) while keeping `PlayerGestures.kt` and `GestureClassifier` untouched; fix `UnlockChip` TalkBack label (**UX-17**).
4. Update `PlayerChromePolicy` & `ChromeHitRegistry` unit tests (`TraceabilityReconciliationTest.kt`) for the new action slots and responsive breakpoints.
5. Verify transient launch subtitle alignment so first cue never briefly dips below SeekBar (**UX-20**).

### Phase C — Unified Translucent Side Sheets & Portrait Bottom Sheets (Est. 2–3 sessions)
*Replaces all 21 dated centered box dialogs and the bloated 2-level overflow drawer.*
1. Build `PlayerSheetHost`: right-anchored translucent side sheet (`300–380 dp`) in landscape & tablets; rounded bottom sheet in portrait (**UX-02**).
2. Implement tabbed panels (`Audio | Subs | Decoder | Settings` and `Speed | Aspect | Queue | Tools`):
   - **Audio Track panel:** Shows `"Saved for this video"` indicator on restored tracks (e.g., Tamil), channel/format metadata, Disable with checkmark, and inline Sound Boost / Stereo / EQ access.
   - **Subtitles panel:** Consolidates Track selection, `Off ✓`, Size, Color, Background, Lift above controls, and Timing into ONE panel — and persists subtitle style in `Player4Prefs` (**UX-06**).
   - **Decoder panel:** Truthful live video & audio codec readback + `Auto (Hardware first)` / `Software first` selector.
   - **Speed / Aspect / Queue / Sleep Timer / A-B Repeat / Unified Media Info:** Merges duplicate `Video information` & `Properties` (**UX-22**), removes dead `Subtitle → Open`, `Online subtitles`, and `AspectOption.CUSTOM` stubs (**UX-07**, **UX-24**).
3. Add full Compose accessibility semantics (`Role.Button`, `Role.RadioButton`, `heading()`, `liveRegion`, merged info rows — **UX-17**).

### Phase D — Home, Library, Network, Appearance, Premium & Unified Settings (Est. 2 sessions)
1. **Home:** Add **Continue Watching** quick-resume hero strip backed by `PlaybackHistory.snapshot()`; refine folder cards (remove giant 3-dot circle, prevent subtitle truncation — **UX-13**), remove redundant folder subheader (**UX-26**), fix error icon (**UX-27**).
2. **Appearance:** Uniform-height 2-column theme cards, user-friendly labels (`"Ocean Blue"` keeping `"b2_blue"` pref ID), `"Preview"` badge on locked previewed themes, `effectiveLight` subtitle fix (**UX-09**, **UX-28**), and move **App Icon** selector here (**UX-10**).
3. **Network:** Move **StreamBoost Pro Cache Limit** (segmented `16 / 32 / 64 / 128 MiB` chips + live disk usage meter + Clear Cache) into Network; tighten empty states so Favourites stay visible (**UX-10**, **UX-19**).
4. **Unified Settings & Premium:** Expose all persistent playback defaults (Seek Step, Orientation, Default Decoder, Auto-Hide, Keep Screen On, Resume, Auto Play Next, Background Audio) in App Settings → Playback (**UX-05**); upgrade Premium sheet with visual feature cards (**UX-10**).
5. **Tablet Orientation Unlock:** Remove `portrait` lock from `MainActivity` after `rememberSaveable` audit and verify `B2NavRail` + 4-column tablet layout (**UX-11**).

### Phase E — Full Automated Verification & Physical-Device Sign-Off (Est. 1 session)
1. Run local Preview & Release JVM unit tests, Release lint, 16 KB ELF, manifest, and Robolectric native renders.
2. Update `tools/emulator_qa_42.sh` touch targets / assertions for the new chrome and add a **realistic photographic cinema fixture** (gradient/scene frame instead of synthetic test bars!) for clean visual review.
3. Run **one clean CircleCI pipeline** (conserving free-tier credits) and visually inspect every portrait, landscape, Light/Dark, multilingual Tamil, decoder, gesture, lock, and PiP screenshot.
4. Deliver updated Preview APK for physical-device owner QA, Play Billing sandbox verification, and production-signed `3.5.2 → 4.2.0` upgrade verification.

---

## 2. Regression Testing & Release Acceptance Checklist

### Section A — Automated Verification (JVM + CircleCI Android 14 KVM Emulator)
*Must reach **100% PASS (0 failures, 0 crashes)** before requesting owner device QA.*

- [ ] **Preview & Release JVM Unit Tests:** All 480+ tests PASS, including new `SKThemeTokens`, `PlayerChromePolicy`, `ChromeHitRegistry`, `PlayerMath`, subtitle-style persistence, and responsive breakpoint tests.
- [ ] **Static & Packaging Gates:** `lintRelease` = **0 errors**; `check_42_manifest.py` = 3/3 PASS; `check_16kb.py` + `check_no_experimental_native.py` + `zipalign -P 16` = 4/4 ABIs PASS; 18+ Robolectric native renders PASS (covering Dark + Light + all Premium themes).
- [ ] **Playback & Gestures (API 34 Emulator):** Real touch center Play/Pause, horizontal seek swipe (chrome stays hidden), left brightness swipe, right volume swipe, double-tap skip, Fit/Fill/Stretch cycle, Screen Lock + Unlock chip.
- [ ] **Orientation & Continuity (API 34 Emulator):** `1280×720` auto-landscape, `720×1280` auto-portrait, repeated manual portrait ↔ landscape rotation preserving playing state, position, audio, and subtitles.
- [ ] **Multilingual Audio & Subtitle Persistence (API 34 Emulator):** Select Tamil (`ta`) + Subtitles Off → verified preserved across rotation, `swdec:on/off` decoder rebuilds, `KEYCODE_BACK` exit, `force-stop` cold restart, and reopen with resumed position (`>= 18s`) + `Tamil ✓` and `Off ✓` visible in sheets.
- [ ] **Decoder Truthfulness & Engine Rebuilds (API 34 Emulator):** Hardware (`c2.goldfish.h264.decoder`) ↔ Software (`c2.android.avc.decoder`) + audio decoder truthful across queue `next`/`prev`, `bg:on/off`, and `swdec:on/off` with resume OFF.
- [ ] **PiP Lifecycle (API 34 Emulator):** PiP action discoverable when supported (`pipSup=true`), sheets close cleanly on `mode=pinned`, playback continues forward after fullscreen restore.
- [ ] **StreamBoost Pro Cache Eviction (API 34 Emulator):** Populate `> 16 MiB` → `cachelimit:16` evicts `>= 1 MiB` to `<= 16 MiB` → live replacement `SimpleCache` (`gen 1 → 2`) caches new HTTP stream → idle `cacheclear` resets to `0 B`.
- [ ] **Full-Run Logcat Integrity:** 100% preserved logcat scan with **0 `FATAL EXCEPTION`**, **0 `ForegroundServiceDidNotStartInTimeException`**, **0 `CacheException`**.
- [ ] **Visual Inspection Gate (Mandatory):** Manually inspect every rendered screenshot at `360 dp` compact phone, `412 dp` large phone, and `840 dp` tablet (portrait & landscape, Dark & Light, `1.0×` & `1.3×` font scale) — **0 clipping, 0 overlaps, 0 unreadable text**.

---

### Section B — Physical-Device, Play Billing & Upgrade Verification (Owner-Dependent — NEVER Claimed From Emulator)
*Must be explicitly verified on real Android hardware and Play Console before any production release.*

- [ ] **Physical Android Phone QA (Compact + Modern Cutout Phone):**
  - [ ] Home, Continue Watching, Folder browsing, Search, Sort, Light & Dark mode, and all 8 themes (including AMOLED & Obsidian Gold) feel crisp and cohesive with zero launch flash.
  - [ ] Landscape & portrait playback over real cinema files (MKV/MP4, 1080p/4K HEVC/H.264) with real camera cutouts & gesture navigation insets.
  - [ ] Brightness, volume, horizontal seek, double-tap skip, hold-to-speed, and two-finger pinch-to-zoom feel smooth and conflict-free.
  - [ ] Multilingual real-world video (e.g., Tamil + English + Hindi MKV): select Tamil, exit, force-close app, reopen → Tamil audio + exact position + subtitle state restored.
  - [ ] Real SoC HW ↔ SW decoder switch, Bluetooth headphone disconnect/reconnect audio focus, Background Audio notification controls, and PiP entry/exit continuity.
  - [ ] TalkBack screen-reader traversal across Home, Settings, Player Chrome, SeekBar, and Side/Bottom Sheets (verify `48 dp` targets and clean announcements).
  - [ ] Low-end device check (frame pacing, memory usage, zero jank during sheet animations).
- [ ] **Play Billing Sandbox Verification (Licensed Test Account):**
  - [ ] Fresh lifetime purchase flow (`skplayer_ad_free_lifetime`), acknowledgment, and immediate unlock of StreamBoost Pro, all Premium themes, custom app icons, and Premium tools.
  - [ ] App reinstall + **Restore purchases** recovery.
  - [ ] Refund / revocation test → graceful downgrade back to free tier with all free features intact.
  - [ ] Account-switch behavior and offline sealed-cache entitlement persistence across cold restart in Airplane Mode.
- [ ] **Production-Signed `3.5.2 → 4.2.0` In-Place Upgrade (Out-of-Git Keystore):**
  - [ ] Install signed 3.5.2, create playback history, hidden folders, and preferences → upgrade in-place to signed 4.2.0 → confirm zero crashes, 100% playback history migration, hidden folders preserved, preferences intact, and no user data loss.
