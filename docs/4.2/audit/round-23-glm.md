# GLM audit round 23
model: glm-5.3-flash
scope: MainActivity, VideoRepository, Player4Activity/State/MediaPolicy/Prefs, StreamLibrary, SubtitleSidecars, full B2 UI layer (App/Components/Files/HomeScreens/Network/Policy/Prefs/Settings/Sheets/Theme), B2NativePolicyTest — read in full from source; playback helpers (MediaEntry, PlaybackQueueManager, SessionWriter/Store, Player4NotificationService, PlayerScreen lifecycle hooks) read only to verify call sites.

## Findings

### G23-01 | medium | app/src/main/java/com/skplayer/app/MainActivity.kt:166,189-190,658-662
- evidence: In the preview branch of `onCreate` an incoming external URI is consumed (`externalUri = null`, line 166) *before* the cold-start guard at line 189 (`if (savedInstanceState == null && externalUri == null && streamUrl == null && pickedUri == null) restoreDurably()`). The guard's own `userAlreadyActed` check inside `restoreDurably()` (lines 658-659: `selectedVideo != null || externalUri != null || pickedUri != null || streamUrl != null`) therefore can no longer see the external open, and `pendingExternalUri` is not checked either. A stored durable session would be launched via `launchPlayer4(...)` (line ~676) in addition to the shared file, and both intents go to the same `singleTop` Player4Activity with `CLEAR_TOP`, so the second one wins through `onNewIntent`.
- repro: cold start (process dead) → share/open a video into the preview build while a durable session record exists. Both `launchPlayer4` calls fire; the restored queue replaces the just-shared file (or, in the no-permission `pendingExternalUri` case, the restore launches *instead* of the parked share).
- expected: an explicit external open on a cold start must suppress the durable restore, exactly as the line-189 guard intends.
- actual: the guard is defeated by the earlier `externalUri = null`; the restore races the external open.
- caveat (verified): currently latent, not triggerable — the preview application id (`com.skplayer.app.preview`, app/build.gradle.kts:32) has its own storage, and preview's `MainActivity` only ever writes `null` records (`persistSession()` gets `currentSession() == null` because `selectedVideo` is never set on the preview path, SessionWriter.store(null) removes the key). The bug becomes live the moment the preview build starts writing sessions, which the code clearly anticipates (`SessionSummary.merge` restore path, G19-01 comments).
- suggested fix: set a flag (e.g. `externalHandled = true`) when the preview branch consumes or parks an external URI, include `pendingExternalUri != null` in `userAlreadyActed`, and skip `restoreDurably()` when either is set; alternatively run the restore guard *before* consuming `externalUri`.
- verification requirement: a JVM test on the extracted decision (external-open + stored-session ⇒ no restore launch), plus a device/emulator run where a record exists in the preview app and a VIEW intent opens a different file — the shared file must be the one playing.

### G23-02 | high | app/src/main/java/com/skplayer/app/ui/b2/B2App.kt:697-705
- evidence: the B2 Settings "Background audio" switch calls `BackgroundPlayback.setEnabled(context, it)` unconditionally (line 698) and then fires `notificationPermission.launch(...)` with an **empty callback** `{ }` (line 705). The permission result is never read; `backgroundAudio` state and the pref stay `true` even when the user denies. Contrast the in-player path, `Player4State.setBackgroundAudio` (Player4State.kt:1164-1183), which refuses and reports when the grant fails.
- repro: B2 → Settings → Playback → enable "Background audio" → deny the POST_NOTIFICATIONS dialog → open a video with background audio mode active. `Player4Activity.onCreate` builds the process-owned engine (`PlaybackEngineHolder.get`), `onReady` → `Player4NotificationService.show()` returns early on `canPost == false` (Player4NotificationService.kt:202), so no foreground service and no notification exist; `Player4Activity.onStop` deliberately does nothing and `PlayerScreen`'s ON_STOP hook skips process-owned engines (`state.onPause()`, G20-03).
- expected: the switch must not claim "on" unless background audio can actually run; and turning it off must stop an already-running background engine/notification.
- actual: with the pref on and the permission denied, audio keeps playing with the screen off, invisible and uncontrollable (no notification, no Stop action) until the process dies or the user reopens the player and toggles the pref off there. Symmetrically, turning the switch *off* in B2 while the process engine is playing does not call `Player4NotificationService.hide`/`holder.release()`, so playback and the notification continue after the setting says background audio is off.
- suggested fix: route the B2 switch through the same gate as the player (only commit `setEnabled(true)` on a granted result, revert the switch and show a message otherwise), and on `setEnabled(false)` stop any live process engine/notification the way `Player4State.setBackgroundAudio(false)` does.
- verification requirement: emulator test on Android 13+ covering both directions (deny → switch reverts and no uncontrolled background playback; disable while playing → audio and notification stop within a second), plus a screenshot of the reverted switch.

### G23-03 | medium | app/src/main/java/com/skplayer/app/ui/b2/B2App.kt:372,395 (and the same pattern in Player4State.kt:346,425,455,489)
- evidence: `confirmRename`/`confirmDelete` call `B2Files.rename/delete` synchronously from the click handler; `B2Files` (B2Files.kt:43,68,93,110) executes `contentResolver.update(...)`/`contentResolver.delete(...)` directly — blocking binder calls to MediaProvider — on the main thread. The same pattern exists in `Player4State.renameCurrent`/`applyPendingRename`/`deleteCurrent`/`applyPendingDelete`. Only the library scan was moved off-thread (`LaunchedEffect(refreshTick)` uses `Dispatchers.IO`).
- repro: rename or delete a large/slow-storage file (or a provider that is momentarily busy) — the UI thread blocks for the full provider round trip; StrictMode `DiskWriteViolation`/binder latency, possible ANR window on slow devices.
- expected: provider mutations belong on `Dispatchers.IO` with the existing `fileBusy` guard providing in-flight feedback, results applied back on the main thread.
- actual: synchronous main-thread provider calls inside the compose click path.
- suggested fix: wrap `B2Files.rename/delete/completePending` (and the Player4State equivalents) in `scope.launch { withContext(Dispatchers.IO) { ... } }`, keeping `fileBusy`/`pendingAction` semantics unchanged.
- verification requirement: StrictMode penaltyLog run performing a rename and a delete without main-thread binder violations, and the snack/refresh behaviour unchanged.

### G23-04 | medium | app/src/main/java/com/skplayer/app/ui/b2/B2HomeScreens.kt:419,466
- evidence: `B2SearchContent` renders results with `results.forEach { video -> B2VideoRow(...) }` inside a plain `verticalScroll` Column (line 419 + 490-491), not a `LazyColumn`. Every match — each with a `VideoThumbnail` — is composed eagerly as soon as the query yields results.
- repro: type a one-letter query on a library with several hundred videos; all matching rows (thumbnails included) compose at once.
- expected: a list that can exceed one screen must be lazy (as the folder list and folder content already are, `LazyVerticalGrid`/`LazyColumn`).
- actual: full eager composition of the whole result set on every query change; first-frame jank and memory growth scale with library size.
- suggested fix: put the results block in a `LazyColumn` (it cannot be nested in the outer scroll — restructure to a single lazy list with the chip row as item 0, or drop the outer verticalScroll).
- verification requirement: measure first-composition frame time or row-count composition with a large synthetic library before/after; rows off-screen must not be composed.

### G23-05 | medium | app/src/main/java/com/skplayer/app/ui/b2/B2HomeScreens.kt:132,271; B2NetworkScreen.kt:102; B2Components.kt:688
- evidence: icon-only controls below the 48 dp minimum: search "Clear" button (`size = 38`, B2HomeScreens.kt:132), the folder-grid options circle (`.size(40.dp)`, B2HomeScreens.kt:271), the Network "Clear URL" button (`size = 38`, B2NetworkScreen.kt:102) and the sheet "Close" button (`size = 40`, B2Components.kt:688). The codebase's own token is `B2Tokens.tap = 48.dp` (B2Theme.kt) and the default `B2IconButton` size is 48 — these four call sites bypass it.
- repro: TalkBack/pointer-size check or a touch-target audit on the search bar, folder grid card, Network URL field and any open sheet.
- expected: all actionable icon-only targets ≥ 48 x 48 dp (expand the touch area while keeping the visual glyph smaller if the design needs it).
- actual: 38-40 dp targets for dismissal/options controls, hardest to hit precisely where mis-taps are most costly (close/clear vs. the row behind them).
- suggested fix: pass `size = 48` (or add an outer 48 dp clickable box) at the four sites; for the grid-card overlay keep the 40 dp visual and widen the hit area with padding.
- verification requirement: a semantics/DOM audit showing each of the four clickable bounds ≥ 48 dp, plus a screenshot pass.

### G23-06 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:69,133,345
- evidence: `EXTRA_ADOPT` is documented as "Set by the media notification: reopen on whatever is playing instead of a new queue" (line 69), but it is only honoured in `onNewIntent` (line 345). `onCreate` never looks at it: line 133 `requestedEntries()` resolves the adopt-only intent (no `EXTRA_URIS`, no `EXTRA_URI`) to a **full library scan** (or the bundled demo clips when the library is empty) and starts item 0.
- repro: only reachable if a launch carrying just `EXTRA_ADOPT` reaches a fresh `onCreate` (e.g. process death after the paused notification was dismissed but before its PendingIntent was invalidated, or any future caller reusing the extra). Normally the foreground service keeps the process alive, which is why this stays low.
- expected: `onCreate` must treat an adopt-only launch as "attach to the engine's current item", falling back to nothing rather than item 0.
- actual: `hasExplicitSelection()` is false so `openRequested()` tries to adopt, but a fresh engine has no `currentMediaItem`, so it falls through to `openQueue(entries, 0, -1)` — playback of library item 0 (or demo clips) instead of the claimed re-attach.
- suggested fix: in `onCreate`, when `EXTRA_ADOPT` is set and the engine has no current item, finish() back to the library (or show an idle state) instead of resolving a queue.
- verification requirement: an emulator test killing the process and tapping a preserved adopt intent (adb shell am start with only the adopt extra) asserting no playback starts.

### G23-07 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:1602-1608
- evidence: `detach()` opens with a comment claiming "the ticker stays when a loop is armed" (G7-04, lines 1602-1605), but line 1608 cancels it unconditionally (`ticker?.cancel()`), and the immediately following G8-03 comment states the opposite ("it cannot outlive the screen no matter what this code does"). The two comments contradict each other and the code.
- repro: read-only; no runtime effect — the ticker is always cancelled.
- expected: one true statement. Either the A-B loop survives detach (then the code must keep it, which would require a process-scope ticker) or it is screen-scoped (then delete the G7-04 sentence).
- actual: a comment documents a capability the implementation deliberately does not have.
- suggested fix: delete the stale G7-04 sentence and keep the accurate G8-03 wording ("the A-B loop is screen-scoped and stops with the screen").
- verification requirement: comment-only change; assert the wording matches `detach()` behaviour in review.

### G23-08 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:908
- evidence: `(backend as? com.skplayer.app.playback.Media3Backend)?.noteMediaId(it)` — the receiver `backend` is already declared as `com.skplayer.app.playback.Media3Backend` (constructor parameter, line ~78), so the `as?` can never fail and is a no-op cast left over from when the field was a broader backend type.
- repro: code reading only.
- expected: call `backend.noteMediaId(it)` directly (or restore a meaningful abstraction if a non-Media3 backend can exist).
- actual: dead cast that suggests a polymorphism that no longer exists.
- suggested fix: drop the cast.
- verification requirement: compile + existing unit tests; no behaviour change expected.

### G23-09 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:637,830,831
- evidence: three pieces of snapshot state with no consumers/writers: `var inPlayer by mutableStateOf(false)` (line 637) is never read or written anywhere in the module; `var resumePrompt by mutableStateOf<Long?>(null); private set` (line 830) is never assigned and never read — a "resume prompt" feature the state advertises but nothing implements; `hasChromeHint` (line 831) is initialised `true` and only ever set `false` (line 1340), never read.
- repro: repo-wide grep for the three names outside their declarations.
- expected: state that the UI observes must be driven; state nothing observes must not exist (the audit's own dead-control rule).
- actual: dead state objects kept in every recomposition snapshot.
- suggested fix: delete `inPlayer` and `resumePrompt` (or implement the resume prompt if it is on the roadmap), and remove `hasChromeHint` unless a planned hint UI reads it.
- verification requirement: grep shows zero remaining references after removal; build and unit tests pass.

### G23-10 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:1561,1570,1576,1585
- evidence: in `selectAudio`/`selectSubtitle`, `exo.currentTracks.groups.forEach { params.clearOverridesOfType(...) }` calls the idempotent clear once per group (harmless but wrong-shaped), and the selected group is resolved as `exo.currentTracks.groups[choice.groupIndex]` using an index captured by an earlier `refreshTracks()` pass. If tracks change between the sheet being filled and the tap (track change, item transition), the index can point at a different group or out of bounds (`IndexOutOfBoundsException`).
- repro: open the Audio track sheet, let the queue advance to an item with fewer audio groups (the sheet contents are rebuilt on `onTracksChanged`, but a tap racing the transition can still hit the old index), tap a row.
- expected: carry a stable identifier (the `TrackGroup` itself or format id) in `TrackChoice` and look the group up by identity; clear overrides once, outside the loop.
- actual: positional index into a live, mutable groups list.
- suggested fix: store `group.mediaTrackGroup` (or the format id) in `TrackChoice` and resolve it at selection time; hoist `clearOverridesOfType` out of the `forEach`.
- verification requirement: JVM test on the resolution helper plus an emulator run switching tracks across a queue transition without a crash.

### G23-11 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Prefs.kt:35-38,66
- evidence: the KDoc block "Where playback should start. A clip is only resumed when the saved point is past RESUME_MIN_MS and before the end guard…" (lines 35-38) is stranded: the next declaration after it is the `offsetKey` helper (whose own doc starts at line 40), and the function it describes, `resumeAt(key)` (line 66), carries no doc. The resume rule's documentation is detached from the code it documents.
- repro: read the file.
- expected: the resume-policy KDoc sits directly on `resumeAt` (or on the `shouldResume` companion function that implements it).
- actual: two stacked doc blocks, the first orphaned above an unrelated member.
- suggested fix: move lines 35-38 down to `resumeAt`/`shouldResume`.
- verification requirement: doc-only; review the rendered KDoc.

### G23-12 | low | app/src/main/java/com/skplayer/app/MainActivity.kt:611-614,238-246
- evidence: `persistSessionNow()` → `SessionWriter.scheduleNow(currentSession())` encodes the **whole** queue (`playQueue.map(SessionItem::from)`, Base64 of every URI) on the calling thread (SessionWriter.kt:43-46 "Encode and write on the calling thread"), and it runs inside `onSaveInstanceState` and `onStop` on the main thread. The Bundle itself is kept small (only the summary is put into `outState`), but the durable write still pays full serialisation on the UI thread at exactly the moments the system measures (stop/save).
- repro: stop the app with a several-hundred-item queue; trace shows the encode cost inside `onSaveInstanceState` on the main thread.
- expected: the "process may die" flush should hand the already-captured session to the writer thread with a synchronous-enough sink, or at minimum keep the volatile-state encode off the critical path.
- actual: full-queue serialisation on the main thread during lifecycle transitions.
- suggested fix: snapshot `currentSession()` on the main thread, then run `write()`'s encode on the writer executor even for the "now" path (e.g. add a `scheduleNowAsync` that bumps the generation synchronously but encodes off-thread), keeping the ordering rule intact.
- verification requirement: a unit test proving latest-write-wins still holds for the async "now" path, plus a trace/StrictMode check that `onSaveInstanceState` no longer encodes.

## Not audited / limits
- Runtime/device behaviour was not executed in this round: no emulator run, no screenshot, no instrumentation. All findings are from source reading plus targeted cross-file verification (SessionWriter, SessionStore, MediaEntry, PlaybackQueueManager, Player4NotificationService, PlayerScreen lifecycle hooks, app/build.gradle.kts). Claims about triggerability are reasoned, not measured.
- Files outside the declared scope (PlayerScreen.kt, Dialogs.kt, PlayerDialogsExtra.kt, DebugBridge.kt, Media3Backend, PlaybackEngineHolder, SleepTimer, AudioEnhance, PlaybackHistory, SessionRestore, StreamLinks) were read only at the specific call sites needed to confirm or refute a suspicion in the in-scope files; their internal logic was not audited.
- Gesture geometry (seek-row mapping, double-tap zones) lives mostly in PlayerScreen.kt, which is out of scope; only the state-side helpers (`isOnChrome`, `isOnSeekRow`, `onSeek*`) were checked for consistency, not the touch handlers themselves.
- Media3 1.4.1 API usage was checked against the module's own usage patterns, not against the 1.4.1 release notes; `replaceMediaItem`, `setPauseAtEndOfMediaItems` and `setAutoEnterEnabled` are assumed present in the resolved dependency version.
- The debug bridge (`registerDebugBridge`, `handleDebug`) is DEBUG-only and was not exercised.
- Performance claims (G23-03, G23-04, G23-12) cite structure, not measurements; the verification requirements define how to measure them.

## End
AUDIT-DONE
