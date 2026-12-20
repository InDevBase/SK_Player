# Phase 2 — SK Player 4.2 RC1 Home & Library UI/UX audit

Read-only audit of the approved Home/Library design in the RC1 preview build
(`com.skplayer.app.preview`, versionName `4.1.0-preview`, versionCode 28). No design or app code
was changed; this report is the input for owner approval and the three design concepts.

Evidence:
- Local emulator (Android 11, 1080×1920 @ 420 dpi): 18 screenshots + 17 UI trees in
  `research/4.2-evidence/phase2/library/` captured by `harness/phase2_ux_audit.sh`.
- Emuly cloud phone (Android 16, 720×1440 @ 320 dpi): `research/4.2-evidence/phase2/emuly/android16/`.
- Source: `app/src/main/java/com/skplayer/app/ui/LibraryScreen.kt`,
  `VideoThumbnail.kt`, `NowPlayingBar.kt`, `AboutLegal.kt`, `data/PlaybackHistory.kt`,
  `data/HistoryKeys.kt`, `data/ResumeLookup.kt`, `ui/player4/Player4Prefs.kt`,
  `ui/player4/Player4State.kt`.

## Method

1. Drove every reachable Home/Library surface on the local Android 11 emulator with real taps,
   typing and Back navigation; saved screenshot + accessibility tree for each state.
2. Repeated the permission, library, player, dialogs, file-operations flows on Android 16 (Emuly).
3. Measured clickable node bounds from the UI trees against the 48 dp floor
   (126 px at 420 dpi), computed WCAG contrast from the actual palette, and reviewed screenshots
   with an independent vision pass.
4. Cross-checked UI behaviour against source; distinguished confirmed app defects from test-data
   artefacts and platform behaviour.

## Screens/states audited

Home library (portrait, 130 % font scale), sort menu, search (empty / results / no results),
Network stream screen, folder view (Movies), video options menu, Video details dialog, Settings
bottom sheet (top and scrolled bottom), clear-history confirmation, About/Privacy dialog,
hidden-folder snackbar + Settings hidden-folder section, resume/progress state after playback,
Emuly Android 16 permission screens (grant / deny / allow all / notification permission), library
folder with 4–5 real files, player portrait, all 19 dialogs, PiP, notification shade, share
chooser, rename/delete consent dialogs.

## Verified findings

Severity uses the project's audit scale; evidence paths are relative to
`research/4.2-evidence/phase2/`.

### F1 — HIGH — Resume history is split between the 4.2 player and the Library

- **What happens:** after playing a video in the 4.2 player, its position is saved in
  `sk_player_p4.xml` (`pos:<uri>`, `dur:<uri>`), while Home/Library reads
  `PlaybackHistory` (`sk_positions.xml`, hashed `h_<sha256>` entries). Result: no Continue-watching
  rail, no resume/progress overlay ("… left"), no Watched mark, and no “Play from beginning”
  option in the video options menu for anything played in 4.2. The position is still restored when
  reopening in the player itself, so resume only appears broken in the Library.
- **Repro/evidence:** on local Android 11: removed `sk_positions.xml`, played `long_60s.mp4` for
  ~7 s from Movies, returned to Library. `sk_player_p4.xml` has
  `pos:…/media/53 value=16552`; `shared_prefs/sk_positions.xml` does not exist; Home tree has no
  `Continue watching`; Movies row shows no remaining-time overlay. See
  `resume-mismatch/evidence.txt`, `library/screens/15-home-continue-watching.png`,
  `16-folder-progress.png`, `library/trees/15-home-continue-watching.xml`.
- **Source:** `Player4State` saves through `Player4Prefs.savePosition` (raw-URI keys);
  `VideoRow`/`ContinueWatchingCard` call `PlaybackHistory.resumePoint` (SHA-256 keys);
  `LibraryDerived.compute` uses `PlaybackHistory.snapshot`. `PlaybackHistory.save` is used by the
  4.1 player path, not by `Player4State`.
- **Recommendation (needs approval):** write resume updates from `Player4State` through
  `PlaybackHistory` (or make one store delegate to the other), including completion marking, and
  refresh Library derived state when returning from the player. Preserve `Player4Prefs` settings.

### F2 — MEDIUM — Header subtitle truncates and hides the sort mode

- **What happens:** at 1080×1920 / 420 dpi the subtitle
  `3 folders · 25 videos · Newest first` is ellipsized (`3 folders · 25 videos · New…`), so the
  active sort mode is not readable. At 130 % font scale the counts themselves are lost
  (`3 folders · 25 videos…`). The top bar has 4 action icons plus logo, leaving a narrow title
  column with `maxLines = 1`.
- **Evidence:** `library/screens/01-home-portrait.png`, `17-home-fontscale-130.png`,
  `library/trees/01-home-portrait.xml`; source `LibraryScreen.kt` title/subtitle block
  (`subtitleText` concatenates folders, video count and `sortMode.label`; `maxLines = 1`).
- **Recommendation:** keep counts and sort separate (short subtitle or chip/secondary line),
  allow 2-line wrap or dynamic type; do not lose the count at larger font scales.

### F3 — MEDIUM — RC1 preview shows version “4.1.0”

- **What happens:** Library Settings > About and the Privacy dialog show
  `Version 4.1.0 · Offline local player` / `Version 4.1.0 · KARISHAN SIVAKUMAR` while the RC1
  build is the 4.2 line (`versionName 4.1.0-preview`).
- **Evidence:** `library/screens/09-settings-sheet.png`, `13-about-legal.png`,
  `library/trees/13-about-legal.xml` ("Version 4.1.0…"); source `AboutLegal.kt:33
  const val VERSION = "4.1.0"`.
- **Recommendation:** derive the displayed version from `BuildConfig.VERSION_NAME` (or a 4.2
  constant) without touching the stable 4.1 branch.

### F4 — MEDIUM — Sorting and search/network actions disappear inside a folder

- **What happens:** when a folder is open, the top bar only has Back + folder title + Settings.
  Sort, Search and Network stream actions are gated on `folder == null`, so the sort mode cannot
  be changed while viewing the folder even though the folder list honours it.
- **Evidence:** `library/trees/02-folder-portrait.xml` (no Sort/Search/Network nodes);
  `library/screens/02-folder-portrait.png`; source `LibraryScreen.kt` top-bar `actions` block
  (`if (folder == null && !searchOpen) { Network } if (folder == null) { Sort/Search }`).
- **Recommendation:** decide whether sort belongs in folder view (likely yes, at least sort
  order), and keep search reachable or make its absence intentional.

### F5 — MEDIUM/LOW — Clipboard link card dismiss target is 32 dp

- **What happens:** the “Link copied” card’s close `IconButton` is explicitly `32.dp`, below the
  48 dp minimum touch target used everywhere else in the app. (The card itself was not shown on
  device during this audit because no URL was on the clipboard; source-verified.)
- **Evidence:** `LibraryScreen.kt` `ClipboardLinkCard` → `IconButton(onClick = onDismiss,
  modifier = Modifier.size(32.dp))`. Other clickable nodes measured in UI trees are ≥ 48 dp
  (126 px at 420 dpi; e.g., top actions 126×126 px).
- **Recommendation:** keep the 32 dp visual glyph but wrap in a 48 dp touch target.

### F6 — MEDIUM — No 4.2 now-playing/mini-player strip in the Library

- **What happens:** in the preview build `NowPlayingBar` returns immediately (intentionally, to
  avoid binding the 4.1 PlaybackService and creating a duplicate notification, fixed in RC1
  E6-05). When background audio is playing and the user returns to the Library, playback
  continues and the notification exists, but the Library shows no now-playing strip or playback
  controls; the 4.1 builds still show their bar.
- **Evidence:** `NowPlayingBar.kt` preview early-return; local Android 16 background-audio test
  (notification present, Library has no bar); `PHASE2_STATUS.md` / `AUDIT_FIX_HISTORY.md` C6-10.
- **Recommendation:** include a 4.2-aware mini-player in the design concepts (bind directly to
  the 4.2 engine/notification state, not the legacy service).

### F7 — LOW — Settings bottom sheet has no visible scroll affordance; About clipped on first open

- **What happens:** Settings opens as a bottom sheet with the About card partly below the
  viewport; there is no drag handle drawn (the `dragHandle` slot is a 44×4 dp pill but visually
  subtle / the screenshot shows content clipped at the bottom) and no fade hint. Users may not
  know more rows exist. About card and footer are verified reachable after swipe
  (`09b-settings-bottom.png` captures the scrolled state).
- **Evidence:** `library/screens/09-settings-sheet.png`, `09b-settings-bottom.png`,
  `library/trees/09-settings-sheet.xml`; visual review notes.
- **Recommendation:** stronger drag handle/peek height or fade; keep scrolling but make it
  discoverable.

### F8 — LOW — Folder/preview thumbnail badges compete with content

- **What happens:** in folder rows the 50 dp preview thumbnail carries a gradient scrim + a
  bottom-right folder badge; in video rows the red `NEW` badge sits top-left and can overlap
  burned-in text in test media. Long folder names truncate with ellipsis (expected).
- **Evidence:** `library/screens/01-home-portrait.png`, `02-folder-portrait.png`; source
  `FolderRow`/`VideoRow`/`NewBadge`.
- **Recommendation:** in the new concepts give badges a reserved corner or reduce the scrim; keep
  `NEW` only for genuinely new items (current test data makes all recent files NEW, which is
  correct logic).

### F9 — LOW — Unknown metadata is omitted instead of labelled

- **What happens:** `real_mpeg4.avi` has `duration=NULL` in MediaStore; its row has no duration
  pill and its metadata line omits resolution/duration. This is honest (no fake numbers) but reads
  as inconsistent next to populated rows.
- **Evidence:** `library/trees/02-folder-portrait.xml` (`real_mpeg4.avi`, `360 KB · 6 days ago`);
  source `resolutionLabel`/`videoMeta`.
- **Recommendation:** show an explicit “Duration unknown” or placeholder in the detail sheet if
  the design wants consistency without inventing values.

### F10 — LOW — Small overlay typography (9–11 sp) is legible only with strong contrast

- **What happens:** duration/remaining/watched overlays use 9 sp white on 60 % black scrims;
  metadata and video counts use 11 sp. Computed WCAG contrast passes comfortably
  (primary 18.7:1, secondary 6.9:1 on navy, accent 8.6:1, white on NEW red 5.25:1) but 9 sp text
  is below common mobile legibility guidance.
- **Evidence:** contrast computed from `Theme.kt`/`LibraryScreen.kt` palette; screenshots
  `01`, `02`. Touch targets verified: top-bar clickable nodes 126×126 px (48 dp); rows full-width;
  menus/buttons Material defaults. Source scan found only `ClipboardLinkCard` 32 dp violation.
- **Recommendation:** raise overlay type to ≥ 11 sp and review in concepts.

### F11 — LOW — Folder overflow menu vs long-press hide discoverability

- **What happens:** hiding a folder is possible by long-press (snackbar with Undo) or the folder
  overflow “Hide folder” menu; both work on device. Restoring is only in Settings → Show hidden
  folders / Hidden folders. Long-press is not signalled.
- **Evidence:** `library/screens/10-folder-hidden-snackbar.png` (`"Folder" hidden`, Undo),
  `11-settings-hidden-folder.png`; source `FolderRow`, `FolderList`, Settings sheet.
- **Recommendation:** surface Hide in the visible menu/context; keep Undo.

### F12 — INFO — Android 16 permission and edge-to-edge behaviour

- Android 16 shows the new three-way media dialog (Allow limited access / Allow all / Don’t
  allow) and the notification permission dialog; RC1 handles both correctly
  (`ANDROID16_REGRESSION.md`).
- A partially visible last row in a folder screenshot is normal scroll continuation, not
  content clipped under the navigation bar; Android 16 UI-tree bounds keep top bar/controls
  inside the safe area (`07-player-portrait-long-ui.json`). No edge-to-edge defect confirmed.
- Physical-device-only items (sensor rotation, TalkBack speech, thermal) remain NOT VERIFIED.

## Design direction notes for the three concepts (not implemented)

Owner approval is required before any implementation. Inputs from this audit for the concepts:
unified resume/progress across Library and 4.2 player; a 4.2-aware mini-player/now-playing entry;
clearer header summary/sort separation; folder-level sort affordance; version labelling from build
metadata; 48 dp targets; overlay typography ≥ 11 sp; thumbnail/badge visual hierarchy; stronger
settings sheet affordance. Playback chrome and the approved Home/Library structure are preserved
in the current build; no redesign has been implemented.
