# GLM audit round 19
model: GLM (glm-4.6-classifier)
scope: MainActivity.kt and app/src/main/java/com/skplayer/app/ui/player4/MediaEntry.kt (the two in-scope files), verified against the real sources: PlayerScreen.kt, ui/PlaybackPolicy.kt (pipRatio), ui/player4/PipPolicy.kt, ui/player4/Player4Activity.kt (PiP, intentFor), Player4State.kt, PlaybackEngineHolder.kt, PlaybackOwnership.kt, StreamLinks.kt, SessionStore.kt / SessionWriter.kt / PlaybackSession.kt, app/build.gradle.kts (preview build type).

## Findings

### G19-01 | medium | MainActivity.kt:138-146 (restoreDurably + applySession) and MainActivity.kt:317-330 (player branch)
- evidence: `restoreDurably()` runs unconditionally on cold start in every build, including `preview` (`if (savedInstanceState == null && externalUri == null && streamUrl == null && pickedUri == null) restoreDurably()`). It calls `applySession(restored)`, which sets `selectedVideo`, `playQueue`, `restorePending = true`. In `setContent`, `selectedVideo != null` renders the **4.1** `PlayerScreen` — the branch the preview build's own library path explicitly bypasses (`if (isPreviewBuild) { ... launchPlayer4(entries, index, ...) } else { selectedVideo = item; ... }`). Meanwhile the file's own claim is: "Preview: anything handed to the app opens in the integrated 4.2 player" (line ~161) and the preview library comment "the real library opens the integrated 4.2 player".
- repro: In the `preview` build, play a library video to the end so a durable session exists, kill the process from recents, relaunch. Instead of the 4.2 player opening the queue, the 4.1 `PlayerScreen` appears with the restored item.
- expected: On a preview cold start with a stored session, the app should open the 4.2 player with the restored entries and index (matching every other entry point), or the comment/split should not claim "anything passes through the 4.2 player".
- actual: A restored session bypasses the 4.2 player and plays in the legacy 4.1 screen, contradicting the preview invariant; the two players also keep separate sync-offset stores, so subs/audio offsets restored here diverge from what 4.2 uses.
- suggested fix: In `restoreDurably`, when `isPreviewBuild` and a session is restored, call `launchPlayer4(entries.map { MediaEntry.of(it) }, restored.index, startMs = positionMs)` instead of `applySession`, or simply gate restoring into `selectedVideo` off `!isPreviewBuild`.
- verification requirement: Preview build: store a session (play, pause mid-way), kill and relaunch; assert `Player4Activity` is launched with the right index/position and `MainActivity` shows no 4.1 player. Also verify non-preview still restores into the 4.1 screen.

### G19-02 | high | MainActivity.kt:161-172 (preview external-open gate), 667-675 (onNewIntent), 678-684 (openPendingExternal)
- evidence: In the preview build every external open — including an `ACTION_VIEW` share that arrives as a `content://` URI with `FLAG_GRANT_READ_URI_PERMISSION` — is gated behind the broad storage permission: `if (hasVideoPermission(this)) launchPlayer4(...) else pendingExternalUri = uri`. `StreamLinks.acceptsExternal` explicitly allows `content`/`file` because "the system granted read access" (StreamLinks.kt:79-85), but the preview path still waits for `READ_MEDIA_VIDEO` / `READ_EXTERNAL_STORAGE`. On Android 13+, `READ_MEDIA_VIDEO` concerns *files on shared storage*, not the grant the VIEW intent carries; the 4.2 player runs in the same process/uid and can open the granted URI immediately.
- repro: Android 13+ preview build; share a video from another app (Gmail/WhatsApp "open with"). The app lands on the permission screen and stays there until the user grants storage access, even though the file is already readable.
- expected: A `content://` VIEW intent with a read grant plays at once; only `file://` shares (or cases where read is genuinely needed) should route through the permission gate.
- actual: The user is forced through the storage-permission flow for a URI the system already granted; if they deny, `pendingExternalUri` is never resolved and the share silently never opens.
- suggested fix: In the preview branches, gate only on the URI scheme: `content` (and `asset`) pass through to `launchPlayer4` immediately; only `file`/no-scheme waits for `hasVideoPermission` / `pendingExternalUri`.
- verification requirement: Instrumented test on API 33/34: `ACTION_VIEW` with a granted `content://` video, no storage permission granted — player must open it. Same flow with a `file://` URI must still ask.

### G19-03 | medium | MainActivity.kt:159-172 + 665-673 (pendingExternalUri not saved)
- evidence: `pendingExternalUri` is a plain field, never written to `onSaveInstanceState` (which saves only `STATE_EXTERNAL/PICKED/STREAM/NETWORK_*`), and `onCreate` does not re-read it. In the preview build, an external share that lacks storage permission is parked in `pendingExternalUri` and the user is shown the permission screen; rotating the device (or any config change) recreates the activity with `pendingExternalUri = null`, so when the permission result arrives `openPendingExternal(permissionGranted)` sees `uri == null` and returns: the shared file is dropped.
- repro: Preview build, Android 13+, receive a `file://` (or otherwise storage-gated) share, land on the permission screen, rotate the phone, then grant access. Nothing opens; the share is lost.
- expected: The pending share survives recreation (the grant also arrives post-rotation) and opens once permission is granted.
- actual: `openPendingExternal` no-ops because the field was reset; the user must re-share the video.
- suggested fix: Save `pendingExternalUri` in `onSaveInstanceState` (e.g. `STATE_PENDING_EXTERNAL`) and restore it in `onCreate` before wiring the permission launcher result.
- verification requirement: Instrumented: with permission pending, trigger a config change, grant, assert `Player4Activity` opens the share. Also assert no double-open when no config change occurred.

### G19-04 | low | MediaEntry.kt:92-112 (ofUri — duplicate provider query)
- evidence: `MediaEntry.ofUri` queries the display name from the provider; if `named` is null it falls back to `title`, then executes the **identical** query a second time: `resolved = named ?: title ?: runCatching { query(... DISPLAY_NAME ...) }.getOrNull() ?: uri.lastPathSegment ?: "Video"`. Two identical sequential queries of the same `content://` URI return the same value, so the second block is dead code that adds a binder round-trip on every external open.
- repro: Open any shared `content://` video; the content provider is queried for `DISPLAY_NAME` twice in a row.
- expected: One query; fall back to `title`, then `lastPathSegment`, then `"Video"`.
- actual: A second, always-redundant query on the main thread (lastPathSegment fallback only if both queries return null or blank).
- suggested fix: `val resolved = named ?: title ?: uri.lastPathSegment ?: "Video"` and delete the second query block.
- verification requirement: JVM unit test with a fake `ContentResolver` counting `DISPLAY_NAME` queries — exactly 1 per `ofUri` call; + instrumented check that a provider returning null still falls back to `title`/`lastPathSegment`.

### G19-05 | low | MainActivity.kt:196-201 (pickedUri persist failure swallowed; restore can reopen dead URI)
- evidence: `takePersistableUriPermission(picked, FLAG_GRANT_READ_URI_PERMISSION)` is wrapped in `runCatching` and its result ignored; `pickedUri = picked` is set regardless. `onSaveInstanceState` restores `pickedUri` on recreation. For a provider that grants read only transiently (restricted/one-shot grants), `takePersistableUriPermission` throws, yet the URI is saved; after process death or a later reopen the grant is gone and `PlayerScreen` fails to open, showing "could not be opened".
- repro: Pick a video from a provider that only delivers a non-persistable grant, rotate (recreate), then stop/restart the process. The library-less flow reopens `pickedUri` with no grant.
- expected: Either keep the grant (it normally persists for OpenDocument) and verify it on restore, or treat a failed persist as an ephemeral pick that is not restored after recreation.
- actual: Failure is silently swallowed; the saved URI can be unreadable on restore.
- suggested fix: Capture the exception; if persist fails, still play the current pick but exclude `pickedUri` from `onSaveInstanceState` (or re-check `contentResolver.persistedUriPermissions` on restore and clear if absent).
- verification requirement: Instrumented test with a grant that fails to persist: recreate the activity, restart the process, assert the pick is either re-granted or intentionally dropped (falls back to the library) with no "could not be opened" crash.

### G19-06 | low | MainActivity.kt:243-283 (PermissionScreen semantics)
- evidence: `PermissionScreen` renders decorative text ("SK Player", "PREMIUM OFFLINE PLAYBACK", "Storage access is needed …", "Local video · Subtitles · Picture-in-picture") as plain `Text` with no `Modifier.semantics { clearAndSetSemantics {} }`/`contentDescription = null`, and the three secondary actions ("Play a network link", "Open app settings", "Choose video") are `TextButton`s with no content descriptions. TalkBack announces every decorative string and the generic button labels without a grouped reading order.
- repro: Turn on TalkBack, launch the app with storage permission denied; the screen reads the marketing caption and footer verbatim, and the action buttons are ambiguous.
- expected: Decorative text is either merged into a heading or suppressed; semantic grouping keeps "SK Player" as the page title and the four actions distinct; touch targets stay ≥ 48 dp (they currently do — Material defaults).
- actual: Noisier-than-necessary reading order; unlabelled decorative strings are treated as content.
- suggested fix: Wrap the caption/footer in `Modifier.semantics { clearAndSetSemantics() }` (or give `contentDescription`), keep the four buttons as distinct focusable nodes (they are), and add a heading role to "Storage access".
- verification requirement: Compose semantics test asserting the decorative texts contribute no announced content and the four actionable nodes are present; (device TalkBack sweep optional — not run here).

## Not audited / limits
- No build or emulator run in this container; findings are from static reading plus verified cross-references only. No claim about runtime behaviour beyond what the code shows.
- PiP: I initially suspected `MainActivity.onUserLeaveHint` (line 651-657) dead-ends on Android 12+ and that `pipRatio` produces unbounded ratios. Both are false: only the foreground activity receives `ACTION_USER_LEAVE`, so on 12+ `Player4Activity` (or the 4.1 screen's own `setAutoEnterEnabled` in `ui.PlayerScreen`) handles auto-enter and MainActivity's early return is correct; and `pipRatio` (ui/PlaybackPolicy.kt:104-109) already clamps extremes to the platform's 239:100 / 100:239 bounds. I found no defect in the PiP path and report none.
- Ownership (PlaybackEngineHolder/PlaybackOwnership, MainActivity.kt:599-649): `decide` only releases when no owner/no service and never kills a playing engine (PAUSE on playing-only), and the preview 4.2 engine is a separate holder owned by `Player4Activity`; no defect found.
- Gestures/accessibility beyond `PermissionScreen`: the 4.2 player's chrome lives in Player4Activity/PlayerGestures (out of scope); touch-target and conflict verification for those could not be performed here.
- Media3 1.4.1 internals (ExoPlayer release ordering, audio session teardown) not re-verified; the two in-scope files don't touch them.
- `SessionWriter`/`SessionStore` interplay (double `persistSessionNow()` from `onStop`+`onSaveInstanceState`, generation ordering) checked statically — correct, no finding.

## End
AUDIT-DONE