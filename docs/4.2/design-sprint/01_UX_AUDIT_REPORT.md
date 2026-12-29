# Phase 1 — Complete Whole-App UI/UX Audit Report

**Audited Baseline:** `reconcile/4.2-ta-fixes` @ `040ad6467a49981aa694e27b15f4dd9f4ab998f2`
**Evidence Sources:**
- All 16 Android 14 (API 34) KVM Emulator screenshots (CircleCI Pipeline #6 Job #10, `040ad64`)
- All 18 x86_64 Robolectric Native Renders (CircleCI Pipeline #6 Job #9, `040ad64`)
- Direct source-code inspection across `MainActivity.kt`, `ui/b2/*`, `ui/player4/*`, `ui/AboutLegal.kt`, `ui/NetworkStreamScreen.kt`, `AndroidManifest.xml`, and `res/values*/themes.xml`.
- **Note:** All visual evidence below is from automated Android 14 emulator and native-render captures, not physical phone hardware.

---

## 1. Executive Audit Summary

SK Player 4.2 has a **rock-solid playback and persistence engineering core** (480/480 unit tests, 114/114 emulator assertions, reliable gestures, orientation, Tamil multilingual track persistence, truthful HW/SW decoder switching, PiP, and lease-safe StreamBoost Pro caching). However, the **user-facing UI/UX lags far behind the engineering quality** in five structural ways:

1. **Overcrowded, Equal-Weight Playback Chrome:** A 7-pill bottom utility wall (`Lock | 1× | Audio/TA | Subs | Queue | Fit | Rotate`) plus 4–5 top bar controls and 5 center buttons puts **16–17 simultaneous controls** on screen with flat visual hierarchy.
2. **Dated Floating Box Dialogs & Deep Drawer Nesting:** Core workflows (Audio Track, Subtitles, Decoder, Sound Boost, Subtitle Style) open opaque centered grey dialog boxes that block the video rather than translucent side-sheets (landscape) or ergonomic bottom sheets (portrait), while secondary tools hide inside a 2-level overflow drawer containing duplicated and dead rows.
3. **Fragmented Settings & Misplaced Controls:** Playback preferences are split across **two disconnected Settings screens** (`B2SettingsScreens.kt` vs. in-player `Dialogs.kt`), while the Premium App Icon switcher and StreamBoost cache controls live inside the `ProInfoSheet` purchase sheet instead of Appearance and Network.
4. **Incomplete Theme Synchronization & Light Mode Gaps:** `PlayerScreen.kt` hardcodes deep-navy translucent fills/scrims (`#0B1320`, `#050A12`) even when AMOLED Black, Obsidian Gold, or Emerald Signature is selected; `B2Theme.kt` leaves cool blue-grey surfaces on warm/black themes; `PermissionScreen` and pre-permission `NetworkStreamScreen` bypass `B2Theme` altogether; and Appearance theme cards leak internal developer strings (`"B2 Blue"`, `"Approved default"`).
5. **Accessibility, Touch-Target & Tablet Gaps:** Multiple interactive controls sit below Android's `48 dp` minimum touch target, `B2Sheet` scrims cause accidental dismissals when tapping inside a sheet, `MainActivity` locks orientation to `portrait` even on tablets (defeating its own 720dp `B2NavRail`), directional icons ignore RTL mirroring, and player `Tools → Delete` lacks an in-app confirmation dialog.

---

## 2. Prioritized Defect Register (28 Confirmed Findings)

### Critical Severity (Release-Blocking UX / Safety / Functional-UX Defects)

| ID | Area | Finding & Root Cause | Code & Screenshot Evidence |
|---|---|---|---|
| **UX-01** | **Playback Chrome** | **Overcrowded 7-pill bottom utility wall & flat hierarchy.** Placing 7 equal-weight bordered pills across a single landscape row (`Lock`, `1×`, `Audio/TA`, `Subs`, `Queue`, `Fit`, `Rotate`) alongside 5 center circular buttons and 5 top-bar actions creates severe visual clutter, drops portrait targets below `48 dp` on `320 dp` screens (`344/7 = 49.1 dp` on `360 dp`), and risks truncation at `fontScale >= 1.15f`. | `PlayerScreen.kt:808-891`<br>![Current Landscape](./audit-evidence/02-current-player-landscape.png) ![Current Portrait](./audit-evidence/03-current-player-portrait.png) |
| **UX-02** | **Player Dialogs** | **Opaque centered box dialogs obstruct the video & overflow compact phones.** Audio, Subtitle, Decoder, Speed, and Style controls render inside a fixed `width(340.dp)` opaque centered dialog (`DialogShell`) that blocks the center of the movie during live adjustments (e.g., subtitle styling/sync, audio comparison) and clips horizontally on `360 dp` phones where default Dialog width is `~312–328 dp`. | `Dialogs.kt:308-330`<br>![Audio Dialog](./audit-evidence/04-current-dialog-audio.png) ![Decoder Dialog](./audit-evidence/05-current-dialog-decoder.png) |
| **UX-03** | **B2 Bottom Sheets** | **Accidental sheet dismissal on inside taps.** `B2Sheet` attaches `.clickable(onClick = onDismiss)` to the full-screen scrim behind the sheet, but the foreground sheet `Column` does not consume pointer events. Tapping empty space, headers, or dividers inside any B2 sheet falls through and unexpectedly closes it. | `ui/b2/B2Components.kt:667-689` |
| **UX-04** | **Player Destructive Action** | **Unconfirmed file deletion in player.** Overflow drawer `Tools → Delete` calls `state.deleteCurrent()` directly without an in-app confirmation sheet (unlike B2's `DeleteSheet`). On app-owned or legacy storage paths, a single accidental tap immediately deletes the user's video. | `Dialogs.kt:183`, `Player4State.kt:462-492` |

---

### High Severity (Major Visual, Navigation, Theming & Accessibility Defects)

| ID | Area | Finding & Root Cause | Code & Screenshot Evidence |
|---|---|---|---|
| **UX-05** | **Settings Architecture** | **Fragmented two-settings experience.** App Settings → Playback exposes only 3 switches (`Resume`, `Auto Play Next`, `Background audio`) plus a passive text card telling users to open a video for everything else. Meanwhile, in-player Settings holds `Seek step`, `Auto-hide`, `Keep screen on`, `Orientation`, `Prefer software decoder`, `Subtitle timing`, and `A/V offset` — and misplaces `Subtitle timing` & `A/V offset` under the `DECODER` header. | `B2SettingsScreens.kt:389-435`, `Dialogs.kt:651-761`<br>![Settings Playback](./audit-evidence/11-current-settings-playback.png) |
| **UX-06** | **Subtitle Persistence** | **Subtitle style controls exist in 3 places and are never persisted.** Identical subtitle text-size sliders exist in `Subtitle → Style`, `Subtitle → Panel`, and `Player Settings`, yet `subtitleSize`, `subtitleColorIndex`, `subtitleBackgroundIndex`, and `subtitleRaised` are ephemeral RAM state in `Player4State` and reset on every restart. | `Player4State.kt:329-336, 825`, `Dialogs.kt:463-485, 697-704`, `PlayerDialogsExtra.kt:175-225` |
| **UX-07** | **Overflow Drawer** | **Bloated, duplicated, and stub-filled 2-level drawer.** `Settings` appears 3 times (`Display`, `Subtitle`, `Tools`), `Audio Sync` appears twice (`AV sync` and `Synchronization`), `Select subtitle` and `Picture-in-Picture` duplicate primary bar buttons, `Loop`/`Shuffle` show zero active state checkmarks, and `Subtitle → Open` & `Online subtitles` open dead `"not available"` dialogs. | `Player4State.kt:48-51`, `Dialogs.kt:89-187`<br>![Player Drawer](./audit-evidence/06-current-player-drawer.png) |
| **UX-08** | **Theme Consistency** | **Hardcoded navy glass & mismatched dark surfaces break Premium themes.** `PlayerScreen.kt` hardcodes navy `GlassFill` (`0x780B1320`) and scrims (`0xD8050A12`), visibly clashing with `Midnight AMOLED` (`#000000`), `Obsidian Gold` (`#12100E`), and `Emerald Signature` (`#061911`). Similarly, `B2Theme.kt` only tints `bg` per palette while leaving cool blue-grey `surface` cards (`#171C21`). | `PlayerScreen.kt:318-334, 722-724`, `ui/b2/B2Theme.kt:92-104`, `ui/player4/Theme.kt:23-69` |
| **UX-09** | **Appearance Screen** | **Uneven card heights, leaked internal jargon & locked-icon confusion.** In the 2-column palette grid, `"Midnight AMOLED"` wraps across 4 cramped lines, misaligning row heights; `"B2 Blue"` displays internal QA jargon `"Approved default"`; and previewed/active Premium cards still show a lock icon instead of a preview/active badge. | `B2SettingsScreens.kt:153-387`<br>![Appearance Light](./audit-evidence/08-current-appearance-light.png) ![Appearance AMOLED](./audit-evidence/09-current-appearance-amoled.png) |
| **UX-10** | **Premium & Network IA** | **Weak Premium value presentation & misplaced controls.** Unpurchased `ProInfoSheet` shows a 2-line paragraph and greyed `"Price unavailable"` button with zero visual feature breakdown. Purchased `ProInfoSheet` stacks 4 identical grey buttons (`Use emerald icon`, `Cache limit · 64 MiB` tap-to-cycle, `Clear stream cache`, `Restore`) — misplacing App Icon (belongs in Appearance) and StreamBoost Cache (belongs in Network alongside a visual usage bar). | `B2App.kt:947-1020`, `B2NetworkScreen.kt:213-387`<br>![Premium Free](./audit-evidence/12-current-premium-free.png) ![Premium Active](./audit-evidence/13-current-premium-active.png) ![Network Free](./audit-evidence/10-current-network-free.png) |
| **UX-11** | **Tablet Responsiveness** | **Tablets locked to portrait despite built-in tablet rail.** `AndroidManifest.xml` hardcodes `android:screenOrientation="portrait"` on `MainActivity`, completely preventing landscape browsing on tablets even though `B2Shell` (`maxWidth >= 720.dp`) explicitly implements `B2NavRail` and a 4-column library grid. | `AndroidManifest.xml:59`, `B2Components.kt:276`, `B2HomeScreens.kt:160` |
| **UX-12** | **Touch Targets (< 48 dp)** | **10+ interactive controls violate Android's 48 dp minimum touch target.** Includes player `SeekBar` row (`40 dp`), `B2Button` (`44 dp` / `36 dp`), `B2TextButton` (`36 dp`), `B2VideoRow` overflow (`44 dp`), search chips (`~26 dp`), `AspectDialog` close (`40 dp`) & checkbox row (`44 dp`), `SubtitlePanelDialog` presets (`~28 dp`), `SettingsScreen` chips (`~30 dp`), `EqualizerDialog` presets (`~36 dp`), and `RenameDialog` submit (`~40 dp`). | `PlayerScreen.kt:737`, `B2Components.kt:308,541`, `B2HomeScreens.kt:445,658`, `Dialogs.kt:405,417,475,593,770`, `PlayerDialogsExtra.kt:116` |

---

### Medium Severity (Usability, Polish, Accessibility & Visual Consistency Issues)

| ID | Area | Finding & Root Cause | Code & Screenshot Evidence |
|---|---|---|---|
| **UX-13** | **Home & Discovery** | **No "Continue Watching" quick-resume surface on Home.** Returning users must remember which folder held their last video and drill down to resume. Additionally, Home subtitle truncates `"1 folder · sorted by New..."` on `360 dp` widths, and the folder card 3-dot circle obscures ~25% of the thumbnail corner. | `B2HomeScreens.kt:144-362`<br>![Current Home](./audit-evidence/01-current-home.png) |
| **UX-14** | **Portrait Ergonomics** | **Portrait 16:9 playback wastes 60% of the screen while crowding controls into the bottom 96 dp.** In portrait orientation for horizontal movies, huge pitch-black letterbox areas sit unused while 7 small icon+label controls squeeze tightly along the bottom edge. | `PlayerScreen.kt:336-375`<br>![Current Portrait](./audit-evidence/03-current-player-portrait.png) |
| **UX-15** | **Theme Gaps (Pre-Permission)** | **`PermissionScreen` and pre-permission `NetworkStreamScreen` bypass `B2Theme`.** Both hardcode dark navy colors (`#060D18`, `#43B5FF`), ignore Light mode, and route pre-permission network taps to legacy `NetworkStreamScreen` (missing recents, favourites, and StreamBoost). | `MainActivity.kt:308-327, 921-1009`, `ui/NetworkStreamScreen.kt:73-83` |
| **UX-16** | **Light Mode Launch Flash** | **Hardcoded dark splash/system bars cause flash in Light mode.** Both `res/values/themes.xml` and `values-night/themes.xml` hardcode `#060D18` and `windowLightStatusBar=false`. Also fullscreen player `SettingsScreen` ignores Light mode (`Player4Palette` always passes `light = false`). | `res/values/themes.xml`, `ui/player4/Theme.kt:23-69`, `Dialogs.kt:651` |
| **UX-17** | **TalkBack & Semantics** | **Missing ARIA/Compose roles, headings, and merged rows.** Chrome buttons omit `Role.Button`; `OptionRow`/`Chip` omit `Role.RadioButton`/`selected`; `SettingsGroup`/`DialogShell` omit `heading()`; `AspectDialog` checkbox isn't merged with its label; `UnlockChip` double-announces `"Unlock screen, Unlock"`; hidden-folder `"Show"` buttons lack folder names; `B2NetworkScreen` overrides URL hint with `"URL hint"`. | `PlayerScreen.kt:502,1192`, `Dialogs.kt:317,340,416,665`, `B2NetworkScreen.kt:142`, `B2SettingsScreens.kt:505` |
| **UX-18** | **RTL & Icon Consistency** | **Non-AutoMirrored icons + mixed icon families.** Manifest enables `supportsRtl="true"`, yet directional icons (`ArrowBack`, `PlaylistPlay`, `VolumeUp`, `KeyboardArrowLeft`, `ChevronRight`, `Sort`, `ViewList`) are non-mirrored. B2 shell uses `Icons.Rounded.*` while Player4 uses `Icons.Filled.*`. | `AndroidManifest.xml:30`, `PlayerScreen.kt:521,863,1046`, `Dialogs.kt:112,145,663`, `B2Components.kt:532`, `B2App.kt:616` |
| **UX-19** | **Network Empty States** | **Stacked empty states push Favourites off-screen + legal-style copy wall.** Two tall vertically stacked empty states (`No recent streams` + `No favourites`) clip Favourites at the bottom of the viewport, while a 4-line disclaimer paragraph under StreamBoost reads like dense fine print. | `B2NetworkScreen.kt:213-468`<br>![Network Free](./audit-evidence/10-current-network-free.png) |
| **UX-20** | **Subtitle Launch Timing** | **Transient 1-frame subtitle drop on initial landscape launch.** During initial launch auto-orientation settle before Media3's first cue re-measures, the first subtitle cue briefly renders low before snapping cleanly above the SeekBar (`pad=0.322`). | `PlayerScreen.kt:268-291` |
| **UX-21** | **Background Audio EQ Gap** | **Sound Boost & Equalizer become unavailable when Background Audio is ON.** `AudioEnhance.markExternal()` disables in-player Sound Boost/EQ because `PlaybackEngineHolder` owns the audio session, showing a confusing limitation instead of routing controls to the process-owned engine. | `Player4Activity.kt:234`, `Player4State.kt:1126` |
| **UX-22** | **Duplicate Info Dialogs** | **`Video information` and `Properties` overlap by ~80%.** Users encounter two separate metadata dialogs (`Display → Video information` and `Tools → Properties`) showing nearly identical codec/resolution/duration rows. | `PlayerDialogsExtra.kt:228`, `Dialogs.kt:488` |

---

### Low Severity (Copy, Micro-Alignment & Minor Polish)

| ID | Area | Finding & Root Cause | Code Evidence |
|---|---|---|---|
| **UX-23** | **Terminology Drift** | Inconsistent labels across screens: `"Queue"` vs `"Playlist"`, `"Fill"` vs `"Crop"`, `"Resume Playback"` vs `"Resume where I stopped"`. | `ChromeTap.kt:141`, `PlayerScreen.kt:721,862`, `Player4State.kt:97`, `B2SettingsScreens.kt:398`, `Dialogs.kt:742` |
| **UX-24** | **Dead Option** | `AspectOption.CUSTOM` has `ratio = null` (identical to `DEFAULT`), and `Player4Prefs.landscapeSeekButtons` is persisted/loaded but never read by `PlayerScreen.kt`. | `Player4State.kt:83, 287`, `Player4Prefs.kt:172` |
| **UX-25** | **Alignment** | `SpeedDialog` preset chips (`0.5×`–`2×`) top-left align text inside `48 dp` boxes instead of centering. `RenameDialog` has no Cancel button and shows validation errors via toast instead of inline error text. | `Dialogs.kt:380-385, 580-605` |
| **UX-26** | **Redundant Subheader** | `B2FolderContent` repeats video count in a `38 dp` subheader directly below `B2TopBar`, which already displays count and total size. | `B2HomeScreens.kt:381-390` |
| **UX-27** | **Wrong Error Icon** | Library load-error empty state in `B2App.kt` displays `Icons.Rounded.Search` instead of an error/warning icon. | `B2App.kt:715` |
| **UX-28** | **Theme Subtitle Bug** | Appearance top bar displays raw `light` boolean instead of `effectiveLight` (misleading when previewing dark-only `Midnight AMOLED` while Light mode is selected). | `B2App.kt:664` |

---

## 3. Summary of Audit Priorities for Phase 2 Design

Every design concept in [02_DESIGN_CONCEPTS.md](./02_DESIGN_CONCEPTS.md) is explicitly engineered to resolve **UX-01 through UX-28** systematically — not via incremental CSS/padding tweaks, but through clean information architecture, unified design tokens, modern translucent side/bottom sheets, consistent `Icons.AutoMirrored.Rounded.*` iconography, strict `>= 48 dp` touch targets, first-class Light & Dark mode parity, and realistic cinema presentation.
