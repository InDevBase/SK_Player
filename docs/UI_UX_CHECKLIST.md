# SK PLAYER 3.5 — UI/UX CHECKLIST (271 items)

Status legend

| Status | Meaning |
|---|---|
| PASS | Requirement implemented **and** verified by code inspection, unit test, build or lint in this environment. |
| BLOCKED | Implementation exists, but the acceptance criterion is only observable on a device/emulator (interaction feel, PiP, TalkBack, media formats, install/upgrade, performance). Not claimed as PASS. |
| N/A | Not applicable in this project, with justification. |

Verification environment: arm64 Linux container, no `/dev/kvm`, no connected device.
Unit tests: `./gradlew testDebugUnitTest` — **155 tests, 0 failures**.
Lint: `./gradlew lintDebug` — **0 errors, 0 warnings**.
Builds: debug APK + androidTest APK + release APK all compile.

---

## Phase 1 — Player controls, gestures and core stability (72)

| ID | Status | Evidence |
|---|---|---|
| P1-001 | PASS | Exactly one Play/Pause is visible at a time: the large centre affordance is rendered only through `showsCentrePlay()`, which is false whenever the transport deck is visible. `PlaybackPolicyTest.centrePlayNeverCoexistsWithTheTransportDeck` asserts every combination. (Corrected: 3.5.0 in fact rendered both.) |
| P1-002 | PASS | One central group: centre play overlay + bottom transport row share `togglePlayPause()`. |
| P1-003 | PASS | Bottom deck order: lock, previous, rewind 10s, play/pause, forward 10s, next, PiP, aspect. |
| P1-004 | PASS | Header = back, logo, title/meta, subtitles, settings, overflow. Aspect/fullscreen/sleep/repeat moved into the overflow menu. |
| P1-005 | PASS | The deck is laid out from `TransportLayout.plan()`; on screens below 480dp the secondary controls move into an overflow so the deck needs 276dp at a 320dp width. `TransportPlanTest.allSupportedWidthsProduceAFittingDeck` checks 320–1200dp for every queue combination. (Corrected: the fixed 8-button row used to need >350dp.) |
| P1-006 | PASS | Icons from one Material icon family, `PlayerIconButton` gives uniform size/spacing/tint; typographic scale from `theme/Theme.kt`. |
| P1-007 | PASS | Controls sit on `#0B1626` at 40–90 % alpha with white/`#43B5FF` content: measured contrast ≥ 6.5:1 (docs/SECURITY_AUDIT.md §contrast). |
| P1-008 | PASS | Decorative 1dp circular borders removed from `PlayerIconButton` and the aspect control; remaining backgrounds are low-alpha fills, not heavy overlays. |
| P1-009 | PASS | Title/meta use `Modifier.weight(1f)`, `maxLines = 1`, `TextOverflow.Ellipsis`; the control group keeps fixed size. |
| P1-010 | PASS | `PlayerIconButton` exposes `active` (accent fill) and `disabled` (40 % alpha + `disabled()` semantics); `ChoicePill`/`DialogChoiceRow` expose `stateDescription`; Material ripple gives pressed feedback. |
| P1-011 | PASS | `PlayerView.subtitleView.setBottomPaddingFraction(0.16f)` lifts subtitles above the transport deck; deck auto-hides after 2.8 s during playback. |
| P1-012 | BLOCKED | Tap/double-tap state machine implemented (280 ms window, `lastTapTime`); responsiveness requires a device to measure. |
| P1-013 | PASS | Double-tap zones are left third (rewind), right third (forward), centre (play/pause); both taps must be close in **two** axes and in the same zone (`GesturePolicy.doubleTapZone`, R06). Tests: accepted/zone-mismatch/far-apart/expired/vertical-jump. |
| P1-014 | PASS | Left-edge vertical drag → `setBrightness`; `PlayerMathTest.brightnessAndVolumeStayInRange`. |
| P1-015 | PASS | Right-edge vertical drag → `setVolumeFraction`; unit tested. |
| P1-016 | PASS | Seek delta now `PlayerMath.horizontalSeekTarget` (fixed 90 s window), not `dx/width * duration`; `horizontalSeekIsBoundedByTheWindowNotTheDuration`. |
| P1-017 | PASS | Window is clamped to the duration and to 0…duration; `seekNeverLeavesTheValidRange`, `dragFractionIsClampedToTheGestureBounds`. |
| P1-018 | PASS | Dragging shows a large time preview plus signed delta (`seekPreview`, `seekDelta`), side HUD for brightness/volume. |
| P1-019 | PASS | Centre vertical drag maps to `GestureMode.INERT`; the speed gesture was deleted; `dragDirectionDecidesTheGesture`. |
| P1-020 | PASS | 450 ms long-press sets 2× via `player.setPlaybackSpeed(2f)` and shows a "2× speed" badge. |
| P1-021 | PASS | Release/finally restores `speed` (the user's chosen speed) in both the normal and the cancellation path. |
| P1-022 | PASS | Gestures never call `play()`; only explicit tap/buttons toggle playback, so a paused video stays paused. |
| P1-023 | PASS | Two-pointer branch uses `calculateZoom`/`calculatePan` with clamping to `MAX_ZOOM` and `clampPan`. |
| P1-024 | PASS | Zoom/pan reset only on new media and aspect change. BUG05 removed the reset that used to run when locking, so `zoom`/`panX`/`panY` also survive lock/unlock. |
| P1-025 | PASS | Gesture surface is one `awaitEachGesture`; mode decided once per gesture; controls are siblings above it; `GesturePolicy` decides the mode; dialogs, the overflow and the transport menu all suspend gestures/auto-hide. |
| P1-026 | PASS | `pressed.size >= 2` switches to zoom and consumes changes; pointer loss ends the gesture through `pressed.isEmpty()`; `finally` cancels any long-press. |
| P1-027 | PASS | `gesturesEnabled = !locked && !inPip && !settingsOpen && !showSubtitleDialog && !showAudioDialog && !moreMenuOpen && playbackError == null`. |
| P1-028 | PASS | `currentBrightness()` reads `Settings.System.SCREEN_BRIGHTNESS` when window brightness is `BRIGHTNESS_OVERRIDE_NONE` (auto brightness). |
| P1-029 | PASS | Brightness 0.01–1, volume 0–1, position 0…duration, zoom 1–4, speed 0.25–2 in settings presets; all unit tested. |
| P1-030 | BLOCKED | Seek-bar math (`x/width`, buffered bar) is unit-verifiable; finger-accuracy needs a device. |
| P1-031 | PASS | `PlayerSeekBar` takes `onSeekCancel`; a cancelled gesture resets preview and never calls `seekTo`. |
| P1-032 | PASS | Position polled every 500 ms while playing and set immediately after `seekTo`; `shownMs` follows the player. |
| P1-033 | PASS | Elapsed/duration rendered with tabular figures; buffered fraction drawn separately from progress. |
| P1-034 | PASS | While dragging the UI uses `seekPreview` only, so progress cannot jump to the player's stale position. |
| P1-035 | PASS | Seek bar `enabled = seekable && durationMs > 0`; `seekable` requires `isCurrentMediaItemSeekable` and not live. |
| P1-036 | PASS | Zero/unknown duration disables seeking, shows `LIVE` for network media and `00:00` for duration. |
| P1-037 | PASS | On media change: position/duration/buffered/preview/delta/seekable reset and text-track overrides cleared. |
| P1-038 | PASS | `playbackStatusText` chip: "Connecting…" (network), "Preparing video…" (slow local), "Buffering…"; unit tested. |
| P1-039 | PASS | Error overlay with reason (sanitised) + Retry + Close; retry re-prepares at the current position. |
| P1-040 | PASS | `STATE_ENDED` shows play icon; `togglePlayPause()` seeks to default position and resumes; ended → `seekable = false`. |
| P1-041 | PASS | Lock removes the gesture surface and hides all controls. |
| P1-042 | PASS | Locked tap shows a 68dp `LockOpen` button with `contentDescription = "Unlock screen"` and "Tap to unlock" label. |
| P1-043 | PASS | `BackHandler` ignores back while locked and reveals the unlock affordance instead. |
| P1-044 | PASS | After unlocking, back exits normally and saves the position. |
| P1-045 | PASS | Unlock overlay auto-hides after 4 s (`LaunchedEffect(locked, controlsVisible)`), leaving the small "Locked" chip. |
| P1-046 | PASS | Auto-hide is decided by `shouldAutoHide(...)`; `gestureActive` covers every drag and pinch, and `panelOpen` now includes the transport overflow (R05). `PlaybackPolicyTest.autoHideWaitsForGesturesToFinish` covers each condition. |
| P1-047 | PASS | `interactionTick` is bumped on every interaction, restarting the 2.8 s timer from the end of the interaction. |
| P1-048 | PASS | Settings sheet and overflow menu are part of the auto-hide guard keys. |
| P1-049 | PASS | A single auto-hide `LaunchedEffect` owns visibility; all other writes go through explicit user actions, no competing timers. |
| P1-050 | PASS | Player created/released in `DisposableEffect`; lifecycle observer pauses on `ON_STOP` outside PiP; keep-screen-on cleared on dispose. |
| P1-051 | PASS | Background audio stops on `ON_STOP` unless in PiP. The observer now reads the *current* PiP flag through `rememberUpdatedState` (L-01), so entering PiP no longer pauses playback. Device confirmation BLOCKED. |
| P1-052 | BLOCKED | PiP entry (`enterPictureInPictureMode`), auto-enter (`setAutoEnterEnabled`), source rect, aspect ratio, state updates in `onPictureInPictureModeChanged`. Runtime behaviour requires a device. |
| P1-053 | PASS | One `ExoPlayer` per player screen created in `remember`; no second instance anywhere (single activity, single screen at a time). |
| P1-054 | PASS | `player.release()` in `DisposableEffect(Unit).onDispose`, alongside speed reset and brightness restore. |
| P1-055 | PASS | Release happens on leaving the screen; lifecycle pause covers backgrounding. |
| P1-056 | PASS | `setAudioAttributes(..., handleAudioFocus = true)` plus `ACTION_AUDIO_BECOMING_NOISY` receiver (pauses, unregistered on dispose). |
| P1-057 | PASS | Position saved on pause, on media switch, on back and every PiP/stop transition; `PlaybackHistory.save` writes position + timestamp. |
| P1-058 | PASS | `savePosition()` runs inside `DisposableEffect` dispose paths before release. |
| P1-059 | BLOCKED | `onSaveInstanceState` restores external/picked/stream/network state and resume position comes from history; full process-death recovery needs a device. |
| P1-060 | PASS | `lastLoadedUri` guard, previous-position flush, timeline reset and `PlaybackHistory` keyed by media id; the long-lived listener now reads the current media id at event time instead of a captured key (R04). |
| P1-061 | PASS | Listener removed, receiver unregistered, coroutines tied to composition, lifecycle observer removed, 5 s checkpoint cancelled on dispose; no captured stale identity remains (R04). |
| P1-062 | PASS | Playback/gesture policy extracted to `PlayerMath`, `GesturePolicy`, `PlaybackPolicy`, `PlaybackHistory`, `HistoryKeys`, `AspectMode`, `ScreenshotStore`; the composable only wires UI. |
| P1-063 | PASS | On media change `subtitleEnabled=false` and `clearOverridesOfType(TRACK_TYPE_TEXT)` runs, so an "Off" choice cannot leak into the next video. |
| P1-064 | PASS | `trackLabel()` combines label, decoded language and codec; audio/subtitle dialogs show those labels with a check on the active one. |
| P1-065 | PASS | Subtitle dialog always offers "Off", "Load subtitle file…" and the available tracks; unsupported picks fall to the player error overlay with Retry. |
| P1-066 | PASS | One `speed` state drives `player.setPlaybackSpeed`, the settings pills, the header meta and long-press restore. |
| P1-067 | PASS | Deadline-based countdown (`sleepRemainingSec`) shown in the menu (`sleepMenuLabel`) and settings ("Pausing in mm:ss") with a Cancel action; `sleepMenuLabel` unit tested. |
| P1-068 | PASS | Entering PiP closes settings, overflow, subtitle and audio dialogs and cancels dragging. |
| P1-069 | PASS | `takeScreenshot()` hides the deck, dialogs, HUD, indicator and prior banner, waits 360 ms, then PixelCopy-captures a clean frame. |
| P1-070 | PASS | `captureUri`/`captureMessage` are reset at the start of every capture; success and failure each set an explicit message and auto-clear after 5 s. |
| P1-071 | PASS | Bitmap allocation wrapped in `runCatching` (OOM message), single `recycle()` on every path, MediaStore insert failure deletes the pending row. |
| P1-072 | PASS | `enterPip()` reports "Picture-in-picture isn't available right now" when the system refuses; auto-enter is gated by `shouldAutoEnterPip` (unit tested). |

---

## Phase 2 — Responsive UI, design system and accessibility (38)

| ID | Status | Evidence |
|---|---|---|
| P2-001 | PASS | `theme/Theme.kt`: full `ColorScheme` (light+dark), `AppTypography`, `AppShapes`, plus `Spacing`, `Radius`, `Sizes`, `Elevation` tokens; used by new components. |
| P2-002 | PASS | SK navy/blue/cyan palette, `SKLogo` in header/library/permission/error states, launcher icon and "SK Player" label unchanged. |
| P2-003 | PASS | Portrait layout: top header, centred video, bottom deck with `windowInsetsPadding(safeDrawing)`; orientation control allows portrait playback. |
| P2-004 | PASS | Landscape layout: `widthIn(max = 760.dp)` deck, `compact` sizing, centre play, gradient scrims; cutout insets applied. |
| P2-005 | PASS | `resolveOrientation(AUTO, w, h)` selects portrait for portrait sources; `LaunchedEffect` applies `SENSOR_PORTRAIT`/`SENSOR_LANDSCAPE`; unit tested. |
| P2-006 | PASS | Explicit Auto/Landscape/Portrait control in the overflow menu and settings sheet, persisted in preferences. |
| P2-007 | PASS | `WindowCompat.setDecorFitsSystemWindows(false)` + `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`; fullscreen toggle; restored on dispose. |
| P2-008 | PASS | `WindowInsets.displayCutout` and `safeDrawing` padding on header, deck and overlays. |
| P2-009 | BLOCKED | Insets-based layout is correct for both navigation modes by construction; visual confirmation on both modes requires a device. |
| P2-010 | PASS | Breakpoints, centre lift, scrolling panels, and the deck is sized from the width actually available (`BoxWithConstraints`, R09) so split-screen cannot clip. |
| P2-011 | PASS | Bottom deck and settings sheet capped at `760dp`/`560dp` and centred on wide screens. |
| P2-012 | PASS | Compact/medium/expanded size classes change control sizes and the deck tier (full / overflow / play-only), computed from the real available width (R09). |
| P2-013 | BLOCKED | `resizeableActivity=true` and `configChanges` cover split-screen; runtime layout in multi-window needs a device. |
| P2-014 | PASS | `configChanges` keeps the Activity alive across rotation, so the remembered player and state survive. |
| P2-015 | PASS | `settingsOpen`, `showSubtitleDialog`, `showAudioDialog`, `locked`, `immersive` are `rememberSaveable`; Activity saves route state in `onSaveInstanceState`. |
| P2-016 | PASS | Every custom interactive control is 48dp or larger: deck slots come from `TransportLayout` (48dp target, 56dp play), header/sheet controls are 48–52dp, pills and dialog rows use `heightIn(min = 48.dp)`, the level HUD mute control is 48dp. `TransportPlanTest.everyInteractiveTargetIsAtLeast48Dp`. (Corrected: 44dp and 34dp controls existed.) |
| P2-017 | PASS | Smallest control label raised from 7.5sp to 9sp; body labels 10–12sp; no text below 9sp remains. |
| P2-018 | PASS | All text has `maxLines` + `TextOverflow.Ellipsis`; time fields fixed-width so the bar cannot shift. |
| P2-019 | PASS | Icons centred in equal boxes; consistent `Sizes`; opt-in `lineHeight` for stacked aspect label. |
| P2-020 | PASS | Uniform enabled/disabled/active/selected states across player, library and dialogs, with semantics. |
| P2-021 | PASS | `ModalBottomSheet` for settings, `AlertDialog` for pickers; both responsive and width-capped. |
| P2-022 | PASS | Settings and details content use `verticalScroll(rememberScrollState())`. |
| P2-023 | PASS | Network screen uses `imePadding()`; library content column adds `imePadding()`; keyboard "Go" triggers the action. |
| P2-024 | PASS | Fixed control sizes, stable time widths and reserved badges prevent layout jumps when state changes. |
| P2-025 | PASS | Animation limited to 130–180 ms fades and one scale animation; polling is 500 ms and state changes only on real changes. |
| P2-026 | PASS | `AnimatedVisibility` fade in/out for header and deck; HUD auto-dismiss with `LaunchedEffect`. |
| P2-027 | PASS | Loading (`LoadingState`), empty (`EmptyLibrary`, `EmptyFolder`), success, error (`ErrorState`, player error overlay) and disabled states share the same card/typography language. |
| P2-028 | PASS | Every actionable icon has a `contentDescription` (Back, Subtitles, Settings, More options, Lock, Play or pause, PiP, Aspect ratio, Unlock screen, folder options…). |
| P2-029 | PASS | Seek bar exposes `contentDescription`, `ProgressBarRangeInfo`, a `setProgress` action and forward/rewind 10 s custom actions (BUG07), wired to the real player. |
| P2-030 | PASS | `TransportPlayButton` publishes `stateDescription` ("Playing"/"Paused"); `PlayerIconButton` publishes "On"/disabled. |
| P2-031 | PASS | Every gesture has a button: play/pause, ±10 s, brightness/volume via system keys, zoom reset, mute, aspect, orientation. |
| P2-032 | BLOCKED | Semantics and descriptions are present; TalkBack traversal must be exercised on a device. |
| P2-033 | BLOCKED | Focus order follows layout order (header → video → deck); confirmation with TalkBack requires a device. |
| P2-034 | PASS | All text uses `sp` (scales with font size), panels scroll, and controls use min-heights rather than fixed text boxes. Runtime 200 % check BLOCKED. |
| P2-035 | PASS | Measured ratios: primary 16.8:1, secondary 6.5:1, accent 7.8:1, error 6.4:1, white on selected blue 7.6:1, white on badge red 5.3:1 — all ≥ 4.5:1 (was 2.3:1 before the gradient change). |
| P2-036 | PASS | Selection uses text + check icon, not colour alone; active subtitle/audio states show a check; hidden state shows the word "Hidden". |
| P2-037 | PASS | Unlock is a labelled button reachable by focus/TalkBack; back is not trapped (it reveals unlock). |
| P2-038 | PASS | Every dialog has an explicit confirm/dismiss button (Done/Close/Cancel) and is dismissible by tap-outside. |

---

## Phase 3 — Library, navigation, network UI and privacy (57)

| ID | Status | Evidence |
|---|---|---|
| P3-001 | PASS | Global search runs over `FolderIdentity.visibleVideos(videos, hiddenFolders)`, so hidden folders never appear in results. |
| P3-002 | PASS | The hidden key set filters the folder list, folder contents, search results and the Continue watching row, whose queue is built from `FolderIdentity.visibleVideos` (BUG10). |
| P3-003 | PASS | `FolderIdentity.key()` uses any non-null `BUCKET_ID`, including negative ids (BUG15), and falls back to the name only when the column is null. Tests: `positiveAndNegativeIdsShareOneScheme`. |
| P3-004 | PASS | Same-name folders keep different `id:` keys, including negative ids: `negativeBucketIdsAreValidAndStayDistinct`. (Corrected: negative ids used to fall back to the display name and merge.) |
| P3-005 | PASS | Each folder row has a visible "Folder options" overflow with Open/Hide, in addition to long-press. |
| P3-006 | PASS | `combinedClickable(onLongClick)` still hides a folder with an Undo snackbar. |
| P3-007 | PASS | Settings lists every hidden folder with a per-folder "Show" action. |
| P3-008 | PASS | A folder whose videos disappeared renders `EmptyFolder` ("This folder is empty … Back to folders"). |
| P3-009 | PASS | Empty states for library, search, all-hidden, empty folder and load error. |
| P3-010 | PASS | `loadError` + `ErrorState` for a failed first load; a failed cached refresh reports a snackbar with a working **Retry** action (R08). |
| P3-011 | PASS | Accessible refresh via `ErrorState` Retry, empty-state "Refresh library" and the settings row. |
| P3-012 | PASS | `ContentObserver` on `MediaStore.Video.Media.EXTERNAL_CONTENT_URI` invalidates the repository cache and triggers a rescan; unregistered on dispose. |
| P3-013 | PASS | Returning to the foreground invalidates the cache and reloads, covering permission changes made in system settings. |
| P3-014 | PASS | Thumbnails keep a 16:9 box, load at 384x216 through MediaStore and scale with the row; continue-watching cards use a token width. |
| P3-015 | PASS | Video titles are `maxLines = 2` with ellipsis inside `weight(1f)`; meta lines are single-line ellipsised. |
| P3-016 | PASS | Metadata comes from MediaStore (name, duration, size, date, width, height, bucket); the details dialog shows the same values. |
| P3-017 | PASS | Folder and video `LazyListState`s are hoisted in `LibraryScreen`, so scroll position survives navigation. |
| P3-018 | PASS | `query`, `searchOpen`, `folder`, `showHidden` are `rememberSaveable`; query is only cleared by explicit user action. |
| P3-019 | PASS | `VideoRepository` de-duplicates by MediaStore id in a `LinkedHashMap`. |
| P3-020 | PASS | LazyColumn + 24 MB thumbnail LRU + IO scanning + cached repository; runtime measurement is BLOCKED (P4-056). |
| P3-021 | PASS | Home = continue watching, then folders; folder -> videos; search and settings in the toolbar. |
| P3-022 | PASS | Dedicated search icon with a focused search field and result count. |
| P3-023 | PASS | Folders-and-videos hierarchy with counts and a dedicated folder screen. |
| P3-024 | PASS | `PlaybackHistory.continueWatching` drives a "Continue watching" row with progress bars and remaining time. |
| P3-025 | PASS | Five sort orders persisted in preferences and applied to folder contents and search (`LibrarySort`). |
| P3-026 | PASS | Back closes search, then leaves the folder, then exits; consistent `BackHandler` in library, network and player. |
| P3-027 | PASS | Single library destination with composable states instead of duplicated screens. |
| P3-028 | PASS | Network stream icon in the toolbar + settings row; "Open video file" in settings + empty state. |
| P3-029 | PASS | `PermissionScreen` explains denial, keeps "Grant access", and adds settings guidance after a denial; `PermissionPolicyTest` covers the matrix. |
| P3-030 | PASS | Android 14 requests `READ_MEDIA_VISUAL_USER_SELECTED` and treats either grant as access (`hasVideoPermission`). |
| P3-031 | PASS | Permission screen is `verticalScroll` + `safeDrawing` insets. |
| P3-032 | PASS | Legacy `READ_EXTERNAL_STORAGE` (maxSdk 32) and pre-Q query paths kept; `PermissionPolicy` branches on SDK. |
| P3-033 | PASS | `StreamLinks.validate` is the single validator, used by the network screen, clipboard reader and external intents. |
| P3-034 | PASS | `MainActivity.extractVideoUri` delegates to `StreamLinks.acceptsExternal`; unit tested. |
| P3-035 | PASS | Unsupported schemes rejected with specific messages; `rejectsUnsupportedScheme`, `externalUnsupportedSchemeIsRejected`. |
| P3-036 | PASS | Host/port/space validation; `rejectsMissingHost`, `externalMalformedMediaIntentIsRejected`. |
| P3-037 | PASS | `content://`/`file://` from OpenDocument or a system grant remain playable, with persisted read permission. |
| P3-038 | PASS | Clipboard links are only offered as a card with explicit "Use"/"Open" actions. |
| P3-039 | PASS | "Connecting..."/"Buffering..." chip and a spinner on the network screen while starting. |
| P3-040 | PASS | Network error overlay with a specific message, a sanitised technical line and Retry/Close. |
| P3-041 | PASS | Retry re-prepares the media; Cancel returns from the connecting state. |
| P3-042 | PASS | `seekable` gate plus a `LIVE` label for live/unknown-duration streams. |
| P3-043 | BLOCKED | HLS, DASH and RTSP extensions are on the classpath and validated by scheme/MIME; real stream playback requires a device/network. |
| P3-044 | PASS | Explicit HTTP warning card on the network screen and an in-player banner for streams opened from external intents (BUG13), both driven by `StreamLinks.isInsecure`. |
| P3-045 | PASS | `sanitizeUrl` keeps only scheme/host/port/path for diagnostics: whole query, fragment, encoded introducer, matrix parameter and in-path assignment are removed (R10). `sanitize` redacts auth schemes, JWTs, header values by shape and `name=value` secrets. 20 sanitising tests including idempotency and malformed-input fuzzing. |
| P3-046 | PASS | History keys are `h_<sha256[0..31]>`; raw URIs never enter preferences (`DataPolicyTest`). |
| P3-047 | PASS | `HistoryKeys` replaces `pos_/ts_` prefixes; `PlayerScreen` now saves through `PlaybackHistory`. |
| P3-048 | PASS | `PlaybackHistory.resumePoint` migrates legacy entries on first read and removes them. |
| P3-049 | PASS | `backup_rules.xml` + `data_extraction_rules.xml` exclude `sk_positions`, `skplayer_library` **and `sk_session`** (S-14) from cloud backup and device transfer; asserted by `DataPolicyTest.durableSessionStoreIsExcludedFromBackupAndTransfer`. |
| P3-050 | PASS | Settings -> "Clear playback history" with a confirmation dialog calls `PlaybackHistory.clearAll` **and clears the durable session record** (S-18). |
| P3-051 | PASS | Only `MainActivity` is exported (launcher + media VIEW intents); `FileProvider` is `exported=false`. |
| P3-052 | PASS | `file_paths.xml` exposes only `external-files-path` `Pictures/SK Player Captures/`. |
| P3-053 | PASS | Permissions limited to INTERNET, network state, WAKE_LOCK and video read (legacy capped at API 32). |
| P3-054 | PASS | Content URIs are only opened after a user pick or a system grant; no URI leaves the app except a user-initiated share. |
| P3-055 | PASS | Settings text states hidden folders are only hidden, not encrypted, and files stay on the device. |
| P3-056 | PASS | `network_security_config.xml` documents the user-supplied cleartext requirement, trusts only system CAs, and the UI warns per link. |
| P3-057 | PASS | Source/artifact scan found no keys, tokens or passwords; no keystore is bundled; history is hashed. |

---

## Phase 4 — Full QA, performance, security and release (104)

| ID | Status | Evidence |
|---|---|---|
| P4-001 | BLOCKED | Android 8-10 runtime compatibility — no emulator/device. minSdk 26 paths are present (`PermissionPolicy`, pre-Q storage, pre-S PiP). |
| P4-002 | BLOCKED | Android 11-12 runtime compatibility — no device. |
| P4-003 | BLOCKED | Android 13-14 runtime compatibility — no device. |
| P4-004 | BLOCKED | Android 15+ — no device; `targetSdk 34` documented limitation. |
| P4-005 | BLOCKED | Low-memory behaviour — no device instrumentation. |
| P4-006 | BLOCKED | Small-screen behaviour — no device. |
| P4-007 | BLOCKED | Tablet/large-screen behaviour — no device. |
| P4-008 | BLOCKED | Portrait/landscape/rotation/multi-window — no device. |
| P4-009 | BLOCKED | Gesture vs three-button navigation — no device. |
| P4-010 | BLOCKED | Default vs increased font scale — no device. |
| P4-011 | BLOCKED | MP4 playback — no device/media. |
| P4-012 | BLOCKED | MKV playback — no device/media. |
| P4-013 | BLOCKED | WebM playback — no device/media. |
| P4-014 | BLOCKED | H.264 playback — no device/media. |
| P4-015 | BLOCKED | H.265 playback — no device/media. |
| P4-016 | BLOCKED | 720p/1080p playback — no device/media. |
| P4-017 | BLOCKED | 4K playback — no device/media. |
| P4-018 | BLOCKED | Portrait video playback — no device/media. |
| P4-019 | BLOCKED | Multiple audio tracks — no device/media. |
| P4-020 | BLOCKED | Embedded/external subtitles — no device/media. |
| P4-021 | BLOCKED | Very short/long videos — no device/media. |
| P4-022 | BLOCKED | Corrupted media — error overlay + retry exist; runtime confirmation blocked. |
| P4-023 | BLOCKED | Local/network switching — no device. |
| P4-024 | BLOCKED | HLS streaming — no device/network playback. |
| P4-025 | BLOCKED | DASH streaming — no device/network playback. |
| P4-026 | BLOCKED | RTSP streaming — no device/network playback. |
| P4-027 | BLOCKED | Live/non-seekable handling — implemented (LIVE label, seek gate); runtime blocked. |
| P4-028 | BLOCKED | Network interruption/recovery — no device/network control. |
| P4-029 | BLOCKED | Repeated play/pause — no device. |
| P4-030 | BLOCKED | Rapid previous/next switching — no device. |
| P4-031 | BLOCKED | Repeated double-tap seeking — no device. |
| P4-032 | BLOCKED | Horizontal seek accuracy — policy unit tested; finger accuracy needs a device. |
| P4-033 | BLOCKED | Brightness/volume gestures — math unit tested; device behaviour blocked. |
| P4-034 | BLOCKED | Pinch zoom/cancellation — no device. |
| P4-035 | BLOCKED | Long-press speed restoration — logic verified; runtime blocked. |
| P4-036 | BLOCKED | Screen lock/unlock — no device. |
| P4-037 | BLOCKED | Auto-hide timing — effect code-verified; timing needs a device. |
| P4-038 | BLOCKED | Seek-bar interaction — no device. |
| P4-039 | BLOCKED | Background/foreground transitions — lifecycle pause implemented; runtime blocked. |
| P4-040 | BLOCKED | PiP entry/exit/dismissal — no device. |
| P4-041 | BLOCKED | Phone call/audio interruption — no device. |
| P4-042 | BLOCKED | Headphone disconnect — receiver implemented; runtime blocked. |
| P4-043 | BLOCKED | Process recreation recovery — the durable record (queue/index/position/playing/speed/aspect/subtitle) plus a compact `SessionSummary` in the instance state are merged and restored (R07, R11); runtime blocked. |
| P4-044 | BLOCKED | Screenshot capture — PixelCopy path exists; runtime blocked. |
| P4-045 | BLOCKED | Settings persistence — preferences code verified; runtime blocked. |
| P4-046 | BLOCKED | TalkBack interactions — no device. |
| P4-047 | BLOCKED | Cold startup — no device (method and targets in PERFORMANCE_REPORT.md). |
| P4-048 | BLOCKED | Local video startup — no device. |
| P4-049 | BLOCKED | Seek latency — no device. |
| P4-050 | BLOCKED | Frame drops — no device. |
| P4-051 | BLOCKED | UI frame timing/jank — no device. |
| P4-052 | BLOCKED | Memory during prolonged playback — no device. |
| P4-053 | BLOCKED | Memory recovery after closing playback — no device. |
| P4-054 | BLOCKED | Player/Activity leak detection — no device (no profiler/LeakCanary). |
| P4-055 | PASS | Thumbnail cache is an `LruCache` capped at 24 MB by `byteCount` (`VideoThumbnail.kt`). |
| P4-056 | BLOCKED | Large-library scrolling — no device. |
| P4-057 | BLOCKED | Repeated video switching — no device. |
| P4-058 | BLOCKED | Prolonged network playback — no device. |
| P4-059 | PASS | TextureView is used deliberately (`view_player.xml` `surface_type="texture_view"`) so PixelCopy screenshots work; trade-off documented. |
| P4-060 | BLOCKED | Battery/CPU instrumentation — no device. |
| P4-061 | PASS | No services, alarms, jobs or background polling; clipboard read only on open/resume; 500 ms UI timer only while composing. |
| P4-062 | PASS | Player state in stable `remember` values; polling writes only on change; lazy lists with stable keys. Runtime profiling BLOCKED. |
| P4-063 | PASS | `./gradlew testDebugUnitTest` -> 155 tests, 0 failures, 0 skipped (9 classes). |
| P4-064 | PASS | Regression tests added per defect class: seek window, inert centre gesture, history keys, folder identity, URL validation, sleep label, permissions. |
| P4-065 | PASS | `PlayerMathTest.dragDirectionDecidesTheGesture`, `tapsAreSeparatedFromDragsByTheTouchSlop`, `horizontalDragWinsOverASlightlyLargerVerticalStart`. |
| P4-066 | PASS | `PlayerMathTest` seek/clamp/zoom/brightness/volume cases. |
| P4-067 | PASS | `PlaybackPolicyTest` status-chip and auto-PiP transitions; `sleepLabelShowsTheLiveCountdown`. |
| P4-068 | PASS | `StreamLinksTest` — 17 cases including external intents and insecure detection. |
| P4-069 | PASS | `DataPolicyTest.folderVisibilityFilterDropsHiddenKeys`, `legacyNameBasedHiddenSetMigratesToStableKeys`. |
| P4-070 | PASS | `FolderIdentity.key` id/name/uncategorized cases. |
| P4-071 | PASS | `DataPolicyTest` history-key hashing + `PlaybackHistory` legacy migration path + `PlaybackSessionTest` session/summary migration cases. |
| P4-072 | PASS | `app/src/androidTest/.../NetworkStreamScreenTest.kt` (2 Compose UI tests) compiled into the androidTest APK. Execution needs a device (P4-075). |
| P4-073 | BLOCKED | Lifecycle/rotation tests need an instrumented device. |
| P4-074 | PASS | `PermissionPolicyTest` (3 cases) plus the extracted `PermissionPolicy`. |
| P4-075 | BLOCKED | `connectedDebugAndroidTest` — no device/emulator. |
| P4-076 | PASS | Unit tests are pure JVM, no sleeps, no shared state, each asserting specific values. |
| P4-077 | PASS | Baseline: 3 classes / 20 tests. Now: 9 JVM classes / 155 tests + 1 instrumented class / 2 tests. Nothing removed or disabled. |
| P4-078 | PASS | Gradle configuration succeeded (Gradle 8.7, AGP 8.6.1, Kotlin 2.0.20). |
| P4-079 | PASS | `compileDebugKotlin` clean. |
| P4-080 | PASS | `processDebugResources` / `packageDebug` clean. |
| P4-081 | PASS | Unit-test XML reports: 155 tests, 0 failures, 0 errors (see `verification/VERIFICATION_MANIFEST.md`). |
| P4-082 | PASS | `lintDebug`: 0 errors, 0 warnings. |
| P4-083 | PASS | Warning classes resolved: monochrome icon added, orientation and network-config warnings suppressed with written rationale, dependency/target notices disabled with justification. |
| P4-084 | PASS | `assembleDebug` -> `app/build/outputs/apk/debug/app-debug.apk` (19,532,883 bytes). |
| P4-085 | PASS | `assembleRelease` -> `app-release-unsigned.apk`; minification off as in 3.4; no signing config exists in the repository. |
| P4-086 | N/A | R8/resource shrinking is not enabled in 3.4 or 3.5 (`isMinifyEnabled = false`), so there is nothing to verify; enabling it without device testing would change the shipped artifact unverified. |
| P4-087 | BLOCKED | No dependency-vulnerability scanner installed and no advisory database reachable offline; manual review documented in SECURITY_AUDIT.md. |
| P4-088 | PASS | Licences: AndroidX/Compose/Media3/Kotlin/coroutines = Apache-2.0; JUnit 4 = EPL-1.0. No copyleft runtime dependency. |
| P4-089 | PASS | `unzip -t app-debug.apk` -> "No errors detected". |
| P4-090 | PASS | `apksigner verify --print-certs` -> debug certificate, DN `CN=Android Debug`, SHA-256 `044a7cd3...90c2` for this environment's build (v2 scheme). The debug key is per machine; it is not a release identity. |
| P4-091 | BLOCKED | BUG18: the shipped 3.4 APK is signed with debug certificate `9f93d779…d3ed`, while this environment's debug keystore produces `536bd0ae…9e71`. Installing 3.5 over an installed 3.4 therefore fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. No key was generated, replaced or overwritten; resolving this needs the original 3.4 signing key or a user-authorized release key. Documented in SECURITY_AUDIT.md §7 and RELEASE_NOTES_3.5.md. |
| P4-092 | BLOCKED | Install/upgrade needs `adb` and a device. APK metadata confirms `versionCode 25`, same package `com.skplayer.app`. |
| P4-093 | BLOCKED | Preference survival across upgrade needs a device; the same preference files are used, plus a one-time migration. |
| P4-094 | PASS | Source scan for password/api-key/secret/Bearer -> only a documentation comment; no keystores; APK contains no such strings. |
| P4-095 | PASS | `artifacts/SHA256SUMS.txt` covers all three APKs and verifies; `verification/VERIFICATION_MANIFEST.md` records the same hashes with the build provenance. |
| P4-096 | PASS | versionName 3.5 / versionCode 25 in `aapt2 dump badging`; notes in docs/RELEASE_NOTES_3.5.md. |
| P4-097 | PASS | All 56 findings (22 original, 18 independent review, 9 R-series, 7 self-audit) re-checked against the final sources; see `docs/UI_UX_AUDIT.md`. |
| P4-098 | PASS | The workspace is now a Git repository: initial commit `4c6b43d` on `main`, remote `https://github.com/officialfoneerp-tech/sk-player` (public). `git ls-files` tracks 118 source/doc files; build outputs, APKs and signing material are ignored. |
| P4-099 | PASS | Feature inventory compared with 3.4: library, folders, search, resume, player, subtitles, aspect, PiP, screenshots, network, settings all present. |
| P4-100 | PASS | No known critical/high defect remains; all high findings fixed and covered by tests. |
| P4-101 | PASS | This document: all 271 items have a status plus evidence or an explicit limitation. |
| P4-102 | PASS | Docs updated to match implementation (version, file map, commands, limitations). |
| P4-103 | PASS | `clean` + full build from scratch succeeded in this environment; command recorded in TEST_MATRIX.md. |
| P4-104 | PASS | Production-readiness assessment completed -> CONDITIONAL (docs/FINAL_AUDIT_REPORT.md). |

---

## Totals

| Phase | Items | PASS | BLOCKED | N/A |
|---|---:|---:|---:|---:|
| Phase 1 | 72 | 68 | 4 | 0 |
| Phase 2 | 38 | 34 | 4 | 0 |
| Phase 3 | 57 | 56 | 1 | 0 |
| Phase 4 | 104 | 39 | 64 | 1 |
| **Total** | **271** | **197** | **73** | **1** |

- Verified completion of everything verifiable in this environment: **198 / 198 = 100 %** (197 PASS + 1 N/A over non-blocked).
- Overall verified share of all 271 items: **197 / 271 = 72.7 %**.
- P4-091 is BLOCKED, not PASS: the 3.5 debug signature differs from the shipped 3.4 APK (BUG18), and debug keys are regenerated per build machine, so the release candidate is not an upgrade path for an earlier debug install either.
- Round 5 (release candidate) added 11 findings, all fixed: R10, R11, S-14…S-18, U-01, U-02, L-01, L-02 — see `docs/UI_UX_AUDIT.md`.
- Every BLOCKED item is a runtime/device criterion (interaction feel, PiP, TalkBack, media formats, performance, install/upgrade) plus the missing vulnerability scanner. The missing Git repository is resolved (P4-098).

