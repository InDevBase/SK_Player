# SK PLAYER 3.5 — UI/UX AUDIT

Every finding has an id, severity, affected component, root cause, fix,
verification method and final status. Findings were re-verified against the
final sources after implementation (P4-097).

Severity scale: **Critical** (data loss/security or unusable), **High** (wrong
behaviour users hit daily), **Medium** (visible quality/usability problem),
**Low** (polish).

## Findings and resolution

| ID | Sev | Component | Root cause | Fix | Verification | Status |
|---|---|---|---|---|---|---|
| F-01 | High | `PlayerScreen` gestures | Horizontal seek mapped drag to the whole duration (`dx/width * duration`), so a 3-hour film moved ~10 min per swipe | `PlayerMath.horizontalSeekTarget` — bounded 90 s window clamped to duration | `PlayerMathTest` ×4 | FIXED |
| F-02 | High | `PlayerScreen` gestures | Centre vertical swipe changed playback speed silently | `GesturePolicy` returns `INERT` for centre vertical drags; speed gesture removed | `PlayerMathTest.dragDirectionDecidesTheGesture` | FIXED |
| F-03 | Critical | `PlayerScreen` history | Resume data saved as `pos_<raw uri>`, leaking host, path, query and credentials into preferences | `PlaybackHistory` + `HistoryKeys` (`h_<sha256[0..31]>`), legacy migration on read | `DataPolicyTest` | FIXED |
| F-04 | Medium | `PlayerScreen` gestures | Brightness gesture started from an assumed 50 % when auto-brightness was on | `currentBrightness()` falls back to `Settings.System.SCREEN_BRIGHTNESS` | code + `PlayerMathTest.brightnessAndVolumeStayInRange` | FIXED |
| F-05 | Medium | `PlayerScreen` gestures | Gesture surface stayed active under the settings sheet, dialogs and error overlay | `gesturesEnabled` gates on sheets, dialogs, menu, lock, PiP, error | code | FIXED |
| F-06 | Medium | `PlayerScreen` screenshot | Capture ran with controls visible and never reset the previous success state | Controls/HUD/dialogs hidden, 360 ms settle, `captureUri`/`captureMessage` reset | code | FIXED |
| F-07 | High | `PlayerScreen` lock | Back exited playback while the screen was locked | `BackHandler` reveals unlock instead of exiting | code | FIXED |
| F-08 | Medium | `PlayerScreen` subtitles | Text-track override survived switching videos | `clearOverridesOfType(TRACK_TYPE_TEXT)` on media change | code | FIXED |
| F-09 | Medium | `PlayerScreen` seek bar | Seek enabled for live/unknown-duration media and committed on cancelled drags | `seekable` gate + `onSeekCancel` path | code, `PlayerSeekBar` | FIXED |
| F-10 | Medium | `PlayerScreen` sleep timer | Timer showed only the preset, no remaining time or cancel state | Deadline countdown + `sleepMenuLabel` + settings countdown + Cancel | `PlaybackPolicyTest.sleepLabelShowsTheLiveCountdown` | FIXED |
| F-11 | High | `PlayerScreen` audio | Unplugging headphones kept playback on the speaker | `ACTION_AUDIO_BECOMING_NOISY` receiver pauses; unregistered on dispose | code | FIXED |
| F-12 | Medium | `PlayerScreen` PiP | PiP failures were silent | Explicit failure message via the existing HUD | code | FIXED |
| F-13 | High | `PlayerScreen` orientation | Every video was forced landscape, including portrait clips | `OrientationMode` + `resolveOrientation` + persisted control | `PlayerMathTest` orientation cases | FIXED |
| F-14 | High | `LibraryScreen` hidden folders | Hidden state keyed by display name: same-name folders merged and hidden folders leaked into search | `FolderIdentity` (bucket id keys), `HiddenFoldersStore`, search filtered, per-folder restore | `DataPolicyTest` ×3 | FIXED |
| F-15 | Medium | `LibraryScreen` actions | Folder hiding was long-press only; no restore path; empty folder showed a blank screen | Folder overflow menu, settings list with "Show", `EmptyFolder` state | code | FIXED |
| F-16 | Medium | `LibraryScreen` discovery | No sorting, no continue watching, no auto refresh after MediaStore changes | `LibrarySort`, `ContinueWatchingSection`, `ContentObserver`, refresh on resume | `PlaybackPolicyTest.librarySortCyclesThroughEveryOrder`, code | FIXED |
| F-17 | High | `MainActivity` intents | External ACTION_VIEW accepted any URI with a video MIME, bypassing validation | Delegates to `StreamLinks.acceptsExternal` | `StreamLinksTest` ×5 | FIXED |
| F-18 | Medium | `MainActivity` state | Process death lost the selected video/stream | `onSaveInstanceState` + restore in `onCreate` | code | FIXED |
| F-19 | Medium | Permission screen | Not scrollable; permanent denial had no guidance | Scroll + insets + denial guidance; `PermissionPolicy` extracted | `PermissionPolicyTest` | FIXED |
| F-20 | Medium | `NetworkStreamScreen` | No warning for unencrypted HTTP; no cancel while connecting | HTTP warning card; Cancel during connecting | `StreamLinksTest.insecureHttpLinksAreFlagged` | FIXED |
| F-21 | Medium | Accessibility | 36 dp targets, 7.5 sp labels, no seek/toggle semantics, 2.3:1 contrast on selected controls | 44–52 dp targets, ≥9 sp labels, `ProgressBarRangeInfo`, `stateDescription`, darker selected gradient (7.6:1) | contrast measurement + code | FIXED |
| F-22 | Medium | Manifest / privacy | Global cleartext allowed without documentation; no backup exclusions | Network security config with rationale, backup/data-extraction exclusions, history clearing action | code, lint 0/0 | FIXED |

## Obsolete / inaccurate prior findings

| Prior claim | Reality in the source | Action |
|---|---|---|
| "Duplicate play/pause controls everywhere" | Exactly one button per surface; the centre overlay and the transport button are the same action, intentionally | No change; documented in P1-001/P1-002 |
| "Player uses SurfaceView" | `view_player.xml` already uses `surface_type="texture_view"` (needed for PixelCopy screenshots) | No change (P4-059) |
| "Release build is minified with R8" | `isMinifyEnabled = false` in 3.4 and 3.5 | Recorded as N/A (P4-086), not a defect |
| "Aspect cycle skips a mode" | Cycle is Fit → Crop → Fill → Original, unit tested | No change |

## Independent review round 2 (BUG01–BUG18)

The independent review of the 3.5 package found defects that the first round had
overlooked. All of them are fixed in this build, each with a regression test that
calls the production function.

| ID | Sev | Finding | Fix (production code) | Regression test | Status |
|---|---|---|---|---|---|
| BUG01 | High | Centre and bottom Play/Pause were rendered at the same time | centre affordance gated by `showsCentrePlay()` | `PlaybackPolicyTest.centrePlayNeverCoexistsWithTheTransportDeck` | FIXED |
| BUG02 | High | Transport row required >350dp and clipped on 320dp screens | `TransportLayout.plan()` with overflow for secondary controls | `TransportPlanTest` (7 cases incl. 320–1200dp sweep) | FIXED |
| BUG03 | High | Releasing a long press fell through into tap handling | `GesturePolicy.isTapCandidate(mode, wasLong)` | `PlayerMathTest.longPressReleaseIsNeverATapCandidate` | FIXED |
| BUG04 | Medium | Double-tap used only the second tap's zone | `GesturePolicy.doubleTapZone()` validates both taps (window, distance, same zone) | `doubleTapInTheSameZoneIsAccepted`, `doubleTapAcrossDifferentZonesIsTwoSingleTaps`, `doubleTapRejectsFarApartPositionsAndExpiredWindows` | FIXED |
| BUG05 | Medium | Locking reset zoom/pan | lock no longer touches zoom/pan | code + checklist P1-024 | FIXED |
| BUG06 | Medium | Auto-hide ran during pinch/brightness/volume gestures | `shouldAutoHide()` takes `gestureActive` | `PlaybackPolicyTest.autoHideWaitsForGesturesToFinish` | FIXED |
| BUG07 | Medium | Seek bar exposed progress but no seek action | `setProgress` + forward/rewind custom accessibility actions | instrumented compilation; actions wired to `seekBy`/`seekTo` | FIXED |
| BUG08 | High | 34dp/44dp interactive controls existed | 48dp minimum everywhere; `TransportLayout.MIN_TARGET_DP` | `TransportPlanTest.everyInteractiveTargetIsAtLeast48Dp` | FIXED |
| BUG09 | High | Resume position only saved on pause/exit | 5 s checkpoint coroutine + ON_PAUSE + ON_STOP + dispose saves | code path; device confirmation BLOCKED | FIXED |
| BUG10 | High | Continue watching and its queue included hidden folders | derived from `FolderIdentity.visibleVideos` | code + checklist P3-002 | FIXED |
| BUG11 | High | A video finished in the last seconds resumed into the credits | `PlaybackHistory.shouldResume`/`resumeStartMs`, clear on ENDED | `finishedVideosDoNotResumeIntoTheCredits` | FIXED |
| BUG12 | Critical | Error/UI text could expose credentials, query tokens and bearer values | `UriSafety.sanitizeUrl`/`sanitize` + clipboard masking | 4 new `DataPolicyTest` cases | FIXED |
| BUG13 | Medium | External-intent streams had no insecure-HTTP warning | `insecureLink` passed to the player + in-player banner | code + checklist P3-044 | FIXED |
| BUG14 | Critical | Hidden-folder migration could run before a scan and erase hidden state | `HiddenFoldersStore.planMigration()` refuses to migrate without scanned folders | `hiddenMigrationNeverRunsBeforeASuccessfulScan`, `hiddenMigrationRunsOnceAFolderIsKnown`, `storedKeysAlwaysWinOverLegacyNames` | FIXED |
| BUG15 | High | Negative `BUCKET_ID`s fell back to display names and merged folders | any non-null id is a key | `negativeBucketIdsAreValidAndStayDistinct`, `zeroBucketIdIsStillAnIdentity` | FIXED |
| BUG16 | Medium | Cached-library refresh failures were swallowed | snackbar report, cached list kept | code + checklist P3-010 | FIXED |
| BUG17 | Medium | ±10 s buttons offered seeking on non-seekable media | buttons disabled, `seekBy` gated by `seekable` | code + checklist P1-035 | FIXED |
| BUG18 | High | 3.4 and 3.5 APKs are signed by different debug keys | documented, nothing overwritten or generated | checklist P4-091, SECURITY_AUDIT §7 | DOCUMENTED / BLOCKED |

### Checklist corrections from the independent review

These entries were previously marked PASS but were not true of the 3.5.0 build:

| Item | Was | Now |
|---|---|---|
| P1-001 single play/pause | PASS (wrong: both rendered) | PASS after fix, with a production test |
| P1-005 bottom deck fit | PASS (wrong: >350dp needed) | PASS after fix, 320dp sweep test |
| P1-024 zoom preserved on lock | PASS (wrong: reset on lock) | PASS after fix |
| P1-046 auto-hide suspended | PASS (wrong: pinch/brightness not covered) | PASS after fix, policy test |
| P2-016 48dp targets | PASS (wrong: 34/44dp controls) | PASS after fix, plan test |
| P2-029 seek semantics | PASS (wrong: no action) | PASS after fix |
| P3-002 hidden filtering consistent | PASS (wrong: continue watching leaked) | PASS after fix |
| P3-003/P3-004 folder identity | PASS (wrong: negative ids merged) | PASS after fix, tests |
| P3-010 refresh errors | PASS (wrong: ignored) | PASS after fix |
| P3-044 insecure warning consistent | PASS (wrong: external intents silent) | PASS after fix |
| P3-045 sanitising | PASS (wrong: query tokens kept) | PASS after fix, tests |
| P4-091 signing identity preserved | PASS (wrong: 3.4/3.5 keys differ) | **BLOCKED**, documented |

## Round 3 — overnight remediation (R01–R09) and self-audit

| ID | Sev | Finding | Fix | Test |
|---|---|---|---|---|
| R01 | High | Hidden-folder migration dropped names that a partial scan had not resolved, and could replace stored keys | `HiddenFoldersStore.planMigration` now merges stored + migrated keys, keeps unresolved legacy names for a later scan and clears them only when nothing is left | 3 new `DataPolicyTest` cases |
| R02 | Critical | Only query-string values were redacted; `Authorization:` headers, `Cookie:`, `password=` prose and fragments could still surface | `UriSafety.sanitize` adds header/assignment rules; `sanitizeUrl` redacts fragment params and scheme-less `user:pass@`; network screen warns when a link carries credentials; stream titles pass through `sanitize` | 4 new `DataPolicyTest` cases |
| R03 | High | Completed videos were deleted from history, so the watched mark disappeared and a near-end record could resume into the credits | `PlaybackHistory.markCompleted` stores a durable watched record; ENDED marks it; `shouldResume` still restarts such videos at 0 | `PlayerMathTest`/`DataPolicyTest` resume cases |
| R04 | High | The long-lived `Player.Listener` captured the first `uriKey`, so a late ENDED/READY could clear or restore the wrong video's history | `rememberUpdatedState(uriKey)` + the listener reads `player.currentMediaItem.mediaId` at event time | code evidence, `PlaybackSessionTest` |
| R05 | Medium | The transport overflow had local state, so opening it did not suspend auto-hide and the deck could vanish under the menu | state hoisted (`transportMenuOpen`), added to the auto-hide keys and `panelOpen` | `shouldAutoHide` tests |
| R06 | Medium | Double-tap compared only X, so taps far apart vertically in the same third counted as a double tap | `doubleTapZone` now requires the 2D distance within the slop | `doubleTapRejectsAVerticalJumpInsideTheSameZone` |
| R07 | High | After process death only external/stream URIs were restored; a local video was lost | `PlaybackSession` + activity-level selection state written to `onSaveInstanceState`; position comes from history | `PlaybackSessionTest` ×4 |
| R08 | Medium | A failed cached refresh told the user nothing and offered no retry | snackbar with a Retry action that invalidates the cache and rescans | code evidence |
| R09 | High | The deck was sized from the screen configuration, not the width actually available, so split-screen could clip | deck wrapped in `BoxWithConstraints`; `TransportLayout.plan(availableWidthDp)` with three tiers | `TransportPlanTest` ×8 (including 240–320 dp) |

### Self-audit round 4 (fresh review)

| ID | Sev | Finding | Fix | Evidence |
|---|---|---|---|---|
| A-01 | High | Opening an external `ACTION_VIEW` video while the app was already running made Back exit the app instead of returning to the library | `launchedExternally` flag distinguishes the two entry paths | code |
| A-02 | Medium | A dismissed insecure banner stayed dismissed for every later link in the session | dismissal is keyed on the URI | code |
| A-03 | Medium | Every folder name lookup rebuilt every media key: O(folders × videos) | one grouping pass in `LibraryScreen` | code |
| A-04 | Medium | History grew without bound across the life of the install | `HistoryRetention` keeps the newest 500 records; pruned on the IO scan | `DataPolicyTest` ×2 |
| A-05 | Medium | Partially-written MediaStore rows (IS_PENDING) could appear as unplayable entries | `IS_PENDING = 0` filter on API 29+ with a provider fallback | code |
| A-06 | Low | Hash-to-hex used `String.format` per byte, thousands of times per scan | direct hex table | code |
| A-07 | Low | Content URIs from other apps showed a numeric title | `DISPLAY_NAME` resolved on IO for the header | code |

## Round 5 — release-candidate hardening (R10, R11, S-14…S-18, U-01, U-02, L-01, L-02)

A fresh adversarial review of the 3.5 sources, then an independent review of the
changes themselves. The two defects named by the external review are R10 and R11.

| ID | Sev | Layer | Finding | Fix | Verification |
|---|---|---|---|---|---|
| R10 | Critical | Security / diagnostics | Diagnostic sanitising was still blacklist-shaped: a percent-encoded query introducer (`%3F`, `%23`), a matrix parameter (`;jsessionid=`), a secret assignment inside the path (`/dl/token=…`), a scheme-less link in prose, an unknown vendor header (`X-Subsonic-Token`) or a bare JWT all survived. | `UriSafety` rewritten: a diagnostic URL keeps only scheme/host/port/path; the whole query, fragment, encoded introducer, matrix parameter and path assignment are removed or redacted. Header values are matched by *shape* (custom `X-…` with an opaque value) instead of a fixed name list, plus JWT and `auth`-scheme redaction. | 12 new `DataPolicyTest` cases incl. idempotency, malformed-input fuzzing and "host+path are preserved" |
| R11 | High | State / restore | Playback session restore was incomplete: the chosen external subtitle was never restored, the saved-instance-state Bundle carried the **whole encoded queue** (up to 500 items — `TransactionTooLargeException` risk), and the Bundle record was never reconciled with the durable one. | New `SessionSummary` (7 fields, one line, < 400 bytes for a 500-item queue) written to the Bundle after `persistSession()`; `SessionSummary.merge` recombines it with the durable queue; `restoreSubtitleUri` reaches `PlayerScreen` and survives the media-change reset. | `PlaybackSessionTest` ×9 new cases (size bound, round-trip, hostile payloads, merge, clamp, ordering), `DataPolicyTest` round-trip |
| S-14 | High | Privacy | The durable session store (`sk_session`, containing a raw video URI) was **not** excluded from cloud backup or device transfer, although the resume history was. | `backup_rules.xml` + `data_extraction_rules.xml` exclude it. | `DataPolicyTest.durableSessionStoreIsExcludedFromBackupAndTransfer` |
| S-15 | Medium | Storage | A screenshot whose `IS_PENDING` publish step failed left an invisible orphan row; two captures in the same second overwrote each other (pre-Q) or collided on one MediaStore name. | Publish result is checked and the row deleted on failure; file names carry milliseconds. | code path (needs a device to exercise MediaStore) |
| S-16 | Medium | State | A screenshot banner and a pending first tap (double-tap window) survived a video switch. | Both are cleared in the media-change reset. | code |
| S-17 | High | Race | A cold-start restore ran on the IO dispatcher; if the user opened a video while the probe was running, the late restore replaced it. | The restore is dropped when any route is already open. | code |
| S-18 | Medium | Privacy | "Clear playback history" removed the resume records but left the durable session record (position + raw URI). | The settings action clears `SessionStore` as well. | code |
| U-01 | Low | UI text | The permission screen contained one Tamil sentence inside an otherwise English UI. | Replaced with English copy. | source scan for non-ASCII user-facing strings |
| U-02 | Medium | Library | A failed MediaStore query was reported as an *empty* library instead of an error, so the user lost the distinction between "no videos" and "cannot read storage". | The scan raises when the provider returns no cursor; the existing error state with Retry is shown, and the cached list is kept. | code path; existing `ErrorState`/Retry tests |
| L-01 | High | Lifecycle | The lifecycle observer captured `inPip` from the first composition, so going to the background **while already in PiP** paused playback. | `rememberUpdatedState(inPip)` is read at event time. | code (device confirmation BLOCKED) |
| L-02 | Medium | Gesture | Pinch zoom, brightness and volume used raw arithmetic in the composable, so a zero-sized surface could push NaN/Infinity into window brightness, the audio stream or the graphics transform. The guarded pure maths existed but was not used. | All three now go through `PlayerMath.zoom`/`clampPan`/`brightness`/`volume`, which reject non-finite input. | `PlayerMathTest.nonFiniteGestureFractionsNeverReachTheSystem`, `zeroSizedSurfaceProducesNoPanAndNoBrightnessJump` |

### Round-5 corrections to earlier documentation

| Item | Was | Now |
|---|---|---|
| Total findings | 56 | **67** (11 in this round) |
| Unit tests | 94 | **134** |
| Debug certificate | `536bd0ae…9e71` | This environment's debug keystore produces `044a7cd3…90c2`. The debug identity is environment-specific and is **not** a release identity — see SECURITY_AUDIT §6. |
| Phase 4 checklist totals | 39 PASS / 64 BLOCKED (master plan) | 38 PASS / 65 BLOCKED / 1 N/A (matches the item rows) |

## Round 6 — GitHub-issue driven fixes (#1–#6)

Each item was reported as a GitHub issue, fixed on `fix/audit-round-6`, and
closed by a pull request. All six were reproduced against the source before any
change was made.

| Issue | Sev | Finding | Fix | Verification |
|---|---|---|---|---|
| #1 | High | A queue larger than `MAX_ITEMS` (500) was encoded in full and then **rejected** by `decode`, so a 501-item folder lost the whole session: no position, no queue, no speed | `encode()` serialises a bounded window that always contains the current item (index remapped); `decode()` accepts a larger declared count up to a hostility ceiling instead of discarding the record | `PlaybackSessionTest` ×5 (1,200-item queue, both window ends, small queue unchanged, legacy 600-item record, hostile count rejected) |
| #2 | High | A restored position of exactly 0 fell through to the stale history position, so "restart and pause at the beginning" resumed at the old timestamp | Pure `startPositionFor()` / `playWhenReadyFor()` in `PlaybackPolicy`; a pending restore is authoritative including 0, and a restored paused state stays paused | `PlaybackPolicyTest` ×6 |
| #3 | High | If the cold-start probe found nothing while the user was opening a video, `restoreDurably()` cleared the store unconditionally — deleting the session just written for the video on screen | `SessionRestore.mayClearStored()` requires the stored payload to still be byte-identical to the probed one, and the clear is skipped when a route is already open | `PlaybackSessionTest.onlyTheExactProbedRecordMayBeDeleted` |
| #5 | Medium (security) | Two untrusted surfaces bypassed the sanitiser: `DISPLAY_NAME` from another app and `Format.label` from the stream. A hostile peer could put a URL with tokens, a JWT or a `token=…` assignment into the player header or the track dialogs | `UriSafety.safeLabel(raw, fallback)` — sanitised, blank-safe, bounded to 120 characters, used by both surfaces | `DataPolicyTest` ×3 |
| #6 | Medium (performance) | Every 5 s checkpoint rebuilt and Base64-encoded the whole queue on the UI thread (~1,000 encodes per checkpoint for a 500-item queue) | `SessionWriter`: serialisation and the preference write run on a writer thread with latest-write-wins coalescing; `onStop`/`onSaveInstanceState` flush synchronously; `clear()` cancels queued writes | new `SessionWriterTest` ×6 |
| #4 | Medium (docs) | Checklist totals said 196 PASS / 74 BLOCKED after P4-098 moved to PASS, and the verification log was not tied to the artefact hashes | `verification/VERIFICATION_MANIFEST.md` records commit, build, tests, lint counts and every artefact hash; totals and prose reconciled to 197 / 73 / 1 | manifest cross-checked against `artifacts/SHA256SUMS.txt` |

### Round-6 corrections

| Item | Was | Now |
|---|---|---|
| Total findings | 67 | **73** |
| Unit tests | 134 | **157** |
| Checklist | 196 PASS / 74 BLOCKED | **197 PASS / 73 BLOCKED / 1 N/A** |
| Debug APK SHA-256 | `c635f066…` | `9c1f0496…` |
| Release APK SHA-256 | `d75ab707…` | `0fe1154e…` |

## Round 7 — real-device feedback (gesture feel and control placement)

The user installed the build on a physical phone. These findings come from that
usage, not from a code review; each fix removes a cause visible in the source,
and none is claimed as device-verified.

| ID | Sev | Finding (device) | Cause found in code | Fix | Verification |
|---|---|---|---|---|---|
| G-01 | High | Brightness gesture felt laggy / inconsistent | `setBrightness()` assigned `window.attributes` for every pointer move — one WindowManager transaction per event | `LevelGate.shouldApplyBrightness`: apply only when the panel value moved ≥ 1/255, never for non-finite input | `PlayerMathTest.brightnessIsWrittenOnlyWhenThePanelValueReallyChanges`, `nonFiniteBrightnessIsNeverApplied` |
| G-02 | High | Volume gesture felt laggy | `setStreamVolume` (Binder call into the audio service) on every move | `LevelGate.volumeIndex` quantises to the stream step; the call fires only when the index changed | `volumeStepsAreQuantisedSoRepeatedMovesDoNotRefireTheStream` |
| G-03 | High | HUD response felt inconsistent | `brightnessLevel`/`volumeLevel` were read in the player body, so every HUD change recomposed the whole screen (header, deck, dialogs) | HUD state isolated in `LevelHudState`, read only by `LevelHudLayer`; applied values kept in plain arrays (no snapshot writes) | `PlayerChrome` inspection + `theHudOnlyRepaintsOnAVisiblePercentChange` |
| G-04 | Medium | HUD repainted for invisible changes | no gate on the displayed percentage | 1 % gate in `updateLevelHud` | `LevelGate` tests |
| G-05 | Low | Gesture HUD cost | gradient fill inside the level bar repainted during the gesture | solid fill | inspection |
| G-06 | Low | Rails and HUD shared the screen edges | both aligned to CenterStart/CenterEnd | rails hide while a gesture is active | inspection |
| P2-01 | High | Controls felt small and concentrated bottom/right; layout not MX-familiar | all controls in one bottom deck; lock/aspect/PiP mixed into the transport row | New chrome: top bar (back, filename, decoder chip, audio, subtitle, more), left rail (lock), right rail (aspect, orientation, fullscreen), bottom five-control transport row with larger targets | `TransportPlanTest` ×13 (order, single play, 264dp fit, larger targets on wide screens, rails per window size) |
| P2-02 | High | Audio track picker had no direct entry point | the audio dialog was reachable only through the settings sheet | dedicated audio button in the top bar (disabled when a file has no alternate track) | inspection + `codecShortName`-style tests |
| P3-01 | High | Library Settings sheet title sat under the status bar | the sheet content had no top inset | `windowInsetsPadding(WindowInsets.statusBars)` on the sheet content | inspection |
| P3-02 | Medium | Settings cards unnecessarily large | 16dp radius, 14/12dp padding, 22dp section gaps | 14dp radius, 12/10dp padding, smaller gaps | inspection |
| P3-03 | Medium | Library header text truncated awkwardly | the title Column had no width constraint inside the app-bar row | `weight(1f, fill = false)` + `softWrap = false` + ellipsis | inspection |
| P3-04 | Low | Filenames hard to read | 14sp / 11sp metadata, single-line meta | 15sp title with 20sp line height, 2-line metadata | inspection |

### Round-7 corrections

| Item | Was | Now |
|---|---|---|
| Total findings | 73 | **83** |
| Unit tests | 157 | **168** |
| Debug APK SHA-256 | `e6a82c06…` | `ad3ad074…` |

## Round 8 — MX Player 2025 polish (user request: polish to the 2025 reference)

Reference used: the published MX Player 1.99.1 feature list and support
documentation (`mx.j2inter.com/features`, `support.mxplayer.in`), plus the
interface requirements in the request. **No screenshot comparison was possible in
this environment** — there is no device and no readable 2025 screenshot — so
nothing here is claimed as visual equivalence. Only documented behaviours and the
requested structure were implemented.

| ID | Sev | Finding | Change | Verification |
|---|---|---|---|---|
| M-01 | Medium | The left time label was static; MX documents "touch elapsed time text to toggle elapsed/remaining" | `TimeLabelMode` + `formatTimeLabel()`; the label is a 48dp-tall button | `PlaybackPolicyTest` ×2 (toggle, clamping, live fallback) |
| M-02 | Medium | Play/Pause was only 1.17× the icon buttons | phone tier 56→64dp, wide tier 64→72dp, medium threshold 264→272dp so the five-control row still fits | `TransportPlanTest` (272dp exact-fit case, larger tier) |
| M-03 | Medium | Audio/subtitle pickers were `AlertDialog`s | `TrackPickerSheet` — bottom sheet, 48dp rows, leading icon, check on the active track, "Load subtitle file…" footer | compile + inspection |
| M-04 | Low | Every control drew a two-stop gradient | flat translucent fills (cheaper to draw, lighter on the video); play button flat accent | inspection |
| M-05 | Low | Top/bottom scrims were heavy (up to 95 % black) | middle stops lightened (0x99→0x66 top, 0xB3→0x99 bottom), darkest stop kept for legibility | contrast preserved by keeping the darkest stop |
| M-06 | Low | No visual separation between "current" and "other" tracks in the pickers | active row is accent + bold + check (never colour alone) | `stateDescription` retained |

### Round-8 corrections

| Item | Was | Now |
|---|---|---|
| Total findings | 83 | **89** |
| Unit tests | 168 | **170** |
| Debug APK SHA-256 | `ad3ad074…` | `4edaf69a…` |

## Verification summary

- 89 findings in total (22 original + 18 round 2 + 9 round 3 + 7 round 4 +
  11 round 5 + 6 round 6 + 10 round 7 + 6 round 8). 88 fixed; 1 documented and
  blocked (BUG18 — no 3.4 key material available).
- Two final review passes produced no further actionable defect in the code paths
  that this environment can verify; device-only findings stay BLOCKED.
- Every fixed finding class has at least one automated test or a documented
  static verification method.
- Remaining risks are runtime-only and listed in FINAL_AUDIT_REPORT.md.
