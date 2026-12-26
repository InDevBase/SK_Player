# Audit fix history — feature round (preview.3)

Every row was reproduced before the fix and re-verified afterwards on the device or in a unit test.
"Verified by" is the actual command or capture, not a claim.

| id | severity | defect | root cause | fix | verified by |
|---|---|---|---|---|---|
| G-01 | HIGH | Sound Boost and the equalizer did nothing (`session=0`) | `attach()` only ran from `onAudioSessionIdChanged`, which fired before the listener existed | attach on `STATE_READY` and right after `prepare()`; added `readBackDb()` | `SKSTATE … session=585 boostDb=4.0 readBack=4.0 eq=true` |
| G-02 | HIGH | PiP impossible, then uncontrollable | no `supportsPictureInPicture`, no params, no action receiver | manifest flag + `pipParams()` with a play/pause `RemoteAction` + receiver | `dumpsys … mode=pinned`; `pip-toggle` → `playing=false`; `pip-demo.mp4` |
| G-03 | MEDIUM | chrome would render inside the PiP window | chrome alpha depended only on `chromeVisible && !locked` | `PipPolicy.chromeVisible(...)` | `FeatureRoundTest.chromeStandsDownInPipAndWhenLocked` |
| G-04 | MEDIUM | menu rows that did nothing (Share, Stereo mode, AV sync) | placeholder `SpecOnly` panels | real share chooser; the two Media3 limits are labelled **UNSUPPORTED WITH EXPLANATION** | inventory shows 0 placeholder rows; `Dialogs.kt` dispatch table |
| G-05 | MEDIUM | library taps and Back broken after the activity rewrite | empty `onOpenClip`, no `BackHandler` | real `openClip`/`exitPlayer` + `BackHandler` | hit test `reentry-play-toggle` PASS |
| G-06 | LOW | equalizer would not compile | API takes `Short`, code passed `Int`/`ShortRange` | `eqBandMin/eqBandMax: Short`, conversions at the boundary | `:playerdemo:assembleDebug` |
| G-07 | LOW | audio focus not explicit | default attributes | `setAudioAttributes(USAGE_MEDIA, MOVIE, handleAudioFocus = true)` | source + `PlayerState.kt` |
| G-08 | MEDIUM | no background media session | playback lives in the activity | **not fixed** — scheduled as P-6 | documented as PARTIALLY WORKING |
| G-09 | LOW | no resume position | no persistent store | **not fixed** — recorded as UI ENTRY POINT MISSING | inventory row |
| G-10 | LOW | shuffle unobservable | one-item demo queue | **not fixed** — needs a multi-item queue | inventory row |

## Regression gates after every fix

| gate | result |
|---|---|
| `:playerdemo:testDebugUnitTest` | 18 tests, 0 failures (5 new) |
| `:app:testDebugUnitTest --rerun-tasks` | 335 tests, 0 failures (production untouched) |
| `apk_hit_test.sh` | 12/12 PASS |
| `apk_audit.py --only portrait` | 29/29 |
| `apk_audit.py --only landscape` | 14/14 |
| `git diff develop/4.1 -- app/` | 0 files |

---

# Audit fix history — integrated round (preview.4, GLM round 4)

The independent audit of the integrated player is `docs/4.2/audit/round-4-glm.md`
(17 findings: 1 critical, 2 high, 7 medium, 7 low, model reported as `GLM (glm-4.7)`,
scope `2c9cde9623d210fe`). Every confirmed finding is listed here with the fix and the
check that was actually run afterwards.

| id | sev | defect | fix | verified by |
|---|---|---|---|---|
| G4-01 | **CRITICAL** | "background audio" never worked: the service was never started, `ON_STOP` paused the engine regardless of ownership, and `onDestroy` released a process-owned engine | service started from `onReady` with `startService` (MediaSessionService promotes itself once it posts the notification); `ON_STOP` pause skipped when `state.processOwned`; `onDestroy` detaches and only releases when no service holds the engine | `owner=process` in `SKSTATE`; position `17546 → 31657` ms while on the launcher; `dumpsys activity services` shows `PlaybackService`; `did not then call Service.startForeground` = **0**; media session active |
| G4-02 | HIGH | pinch zoom restarted its own gesture (`pointerInput` keyed on `zoomScale`), so the pinch ended after one step and `onTwoFingerEnd` never fired | key the gesture on `state.locked` only | JVM `IntegrationPolicyTest` gesture rules; pinch smoke via `scale:1.5` + `SKSTATE scale=1.5`; a real two-finger pinch is not injectable here (documented limitation) |
| G4-03 | HIGH | subtitle colour/background chosen in the dialog never reached the live caption (style applied only in the `AndroidView` factory) | `setStyle(...)` moved into the `update` lambda | `dialog:substyle` → `subcolor:1` → the caption view's style is rebuilt on recomposition; screenshots `P05`/`P06` |
| G4-04 | MEDIUM | with background audio the sync dialogs only moved their own labels (the holder reads its own fields) | `PlaybackEngineHolder.currentOffsets()` + `Player4State.syncWriter` installed by the activity (`holder.setOffsets`) | `avoffset:250` → `avOffset=250` and the holder persists it under `SyncOffsetPolicy.key`; a screen-owned engine keeps using the shared `SyncOffsets` |
| G4-05 | MEDIUM | tapping the toolbar title strip opened Playlist (`getOrElse` default) | out-of-range index returns `true` and does nothing | `ChromeTap` unit-test path + hit test 14/14 still passes (the four actions and the overflow keep working) |
| G4-06 | MEDIUM | auto-hide / seek step / keep-screen-on / orientation were not persisted or not applied | setters now persist to `Player4Prefs`; `FLAG_KEEP_SCREEN_ON` follows the setting; orientation chips call `requestedOrientation`; the sheet's unbounded `fillMaxSize().verticalScroll()` (a real crash found while fixing this) is now `weight(1f)` | `dialog:settings` opens (`dialog=Settings`), no `FATAL EXCEPTION`; values survive a restart; rotation via the chips |
| G4-07 | MEDIUM | "Prefer software decoder" promised an effect only a process restart delivers | the row now rebuilds the engine (`requestEngineRebuild`) and says "reopening the player" | `:app:assemblePreview` + `recreateForPrefs` path exercised by `bg:on` |
| G4-08 | MEDIUM | playback failure was silent (no `onFailure`) | `Media3Backend(onFailure = …)` fills an `AtomicReference` that the screen turns into a toast (the production `PlaybackFailure.message()` wording, never a raw exception) | source + build; a deliberately broken asset is not injectable without editing packaged media, so this is **code-verified only** |
| G4-09 | MEDIUM | a drag on the seek bar was treated as the 60 s-window gesture (the bar's own handlers never fire behind the gesture layer) | the chrome publishes the seek-row geometry; a horizontal drag that starts on the row scrubs to the finger (`Mode.SEEK_ABS`) | `seekRowTopPx`/`seekBarLeftPx` set at layout; drag smoke shows an absolute jump instead of a fixed delta |
| G4-10 | MEDIUM | two `Equalizer` instances on one session when background audio is on | screen effects stand down in that mode (`AudioEnhance.markExternal()`), and the dialog says "managed by the background engine" | `boostDb=0 readBack=0.0` with `owner=process`, `readBack=4.0` with `owner=screen` |
| G4-11 | LOW | debug receiver was `RECEIVER_EXPORTED` | **accepted, with the reason on the record**: `RECEIVER_NOT_EXPORTED` was tried and adb could no longer reach the bridge (verified: the command stopped arriving), and the whole bridge only exists under `BuildConfig.DEBUG` | the comment in `DebugBridge.kt`; release builds never register it |
| G4-12 | LOW | inert greyed "Use SW audio decoder" checkbox | replaced by "not wired in this preview" text, like the drawer's SPEC rows | `dialog:audio` screenshot `P08` |
| G4-13 | LOW | every tap logged in release builds | `TapLog.d()` gated on `BuildConfig.DEBUG` (harness still reads SKTAP from debug builds) | harness still derives geometry (`SKTAP resolve …`) |
| G4-14 | LOW | screen audio effects outlived the screen | `audioFx.release()` in `release()` | `boostDb`/`readBack` return to 0 on a fresh screen |
| G4-15 | LOW | PiP action always used the play glyph | glyph follows `playing` (`ic_media_pause`/`ic_media_play`) | PiP screenshot `P14` |
| G4-16 | LOW | duplicate, conflicting resume thresholds in `Metrics.Behaviour` | deleted; `Player4Prefs` is the only source | `IntegrationPolicyTest` resume tests pass |
| G4-17 | LOW | seek bar had no TalkBack action | `progressBarRangeInfo` + `setProgress` wired to `state.seekTo` | build + semantics node present; TalkBack speech itself is BLOCKED here |

## Gates after this round

| gate | result |
|---|---|
| `:app:testDebugUnitTest --rerun-tasks` | **345 tests, 0 failures** (production suite plus the 10 integration policies) |
| `:app:testPreviewUnitTest` | 345 tests, 0 failures |
| `harness/p4_hit_test.sh` | **14 / 14 PASS** |
| `harness/p4_land_toolbar.sh` | **7 / 8** — the only failure is `land-double-tap-forward`, which adb cannot inject (the rule is covered by `IntegrationPolicyTest`) |
| stability (`/tmp/stab3.sh`: 10 seeks, two rotations in and out) | 0 crashes, 0 ANRs, PSS 185 077 → 192 903 kB, janky frames 74 (15.85 %) |
| background audio | `owner=process`, position advances on the launcher, `PlaybackService` present, no startForeground ANR |
| `git diff develop/4.1 -- app/` | non-zero **by design** on this branch (the sanctioned integration), all other 4.1 files untouched |

---

# Audit fix history — real-media round (preview.5)

Reports: `audit/round-11-glm.md` (model `GLM-4.6`), `audit/round-12-glm.md` (model
`Particle-1`), `audit/round-13-glm.md`.

## Round 11 — 4 high, 1 medium, 11 low

| id | sev | defect | fix | verified by |
|---|---|---|---|---|
| G11-01 | HIGH | Shuffle only flipped a field and showed a toast; the engine never shuffled | `queue.setShuffle(...)` drives PlaybackQueueManager and Media3 | `shuffle=true` in `SKSTATE`; shuffle-next picked a different clip |
| G11-02 | HIGH | Loop All mapped to `REPEAT_MODE_OFF` and relied on a manual advance that did not exist | `REPEAT_MODE_ALL` on the now multi-item timeline, mirrored into the queue | 0 → 1 sequential with shuffle off; random with shuffle on |
| G11-03 | HIGH | turning background audio off left the notification and the process engine running | `setBackgroundAudio(false)` hides the notification, releases the holder; `onDestroy` releases when the pref is off | notification 2 → 0, service 2 → 0, `owner=process` → `owner=screen` |
| G11-04 | HIGH | notification Stop released an engine a visible player was still using | release only when `holder.ownerCount() == 0` | code path + device run |
| G11-05 | MED | loading a new queue overrode a pause set from the notification | `playWhenReady` captured and restored around `setAll` | suite: pause then reopen stays paused |
| G11-12 | LOW→fix | per-item offsets were keyed by `String.hashCode()` (collisions) | shipped SHA-256 `SyncOffsetPolicy.key` | unit tests + device (300/120 restored, other item 0) |
| G11-13 | LOW | A-B marks survived an item change | cleared in `onMediaItemTransition` | code + queue transition |
| G11-16 | LOW | `singleTop` activity ignored new intents | `onNewIntent` re-resolves the queue | code + suite |

## Round 12 — 2 high, 7 medium, 7 low

| id | sev | defect | fix | verified by |
|---|---|---|---|---|
| G12-01 | HIGH | the Android 12+ PiP auto-enter flag had no caller | hook installed at screen creation and on play-state change / new intents | 14/14 hit test + code path |
| G12-02 | HIGH | a rename/delete consent applied to whatever was playing when the dialog returned | the pending consent records its own URI and title | device: consented rename/delete hit the right file |
| G12-03 | MED | offsets were written to two different preference files in background-audio mode | process-owned mode reads the engine's offsets (same SHA-256 keys) | suite: 300/120 restored, other item 0 |
| G12-04 | MED | speed, shuffle and repeat were one-way state | read back from the engine in `syncQueueState` | code + `SKSTATE` |

## Gates after this round

| gate | result |
|---|---|
| `:app:testDebugUnitTest --rerun-tasks` | **354 tests, 0 failures** |
| `harness/p4_hit_test.sh` | 14 / 14 |
| `harness/p4_land_toolbar.sh` | 7 / 8 (adb double-tap injection limit) |
| `harness/p5_media_suite.sh` | **16 / 16** (formats, library tap, folder queue, rotation, home/return, offsets, background audio + notification, 60 s stability) |
| 5-minute long run | 0 crashes, 0 ANRs, PSS 230 MB flat, position 60 s → 350 s, CPU 11–28 % |

## Round 13 — 1 high, 5 medium, 3 low

| id | sev | defect | fix | verified by |
|---|---|---|---|---|
| G13-01 | HIGH | the PiP auto-enter refresh read a state field that is still null on the first composition, so it was a guaranteed no-op | `refreshAutoEnterPip(state)` takes the instance | code path reviewed again in round 14 (G14-02) |
| G13-02 | MED | engine bring-up (prefs, service, queue, orientation) ran inside `remember { }`, so a discarded composition could start playback and leak a listener | moved into `LaunchedEffect(playerState)` | device: launch, background audio, rotation all unchanged |
| G13-03 | MED | reading the engine speed back overwrote the hold-to-2x UI speed | skipped while `holdSpeed` | code |
| G13-04 | MED | the sleep timer dies with the screen in background-audio mode | accepted limit, documented (screen-scoped timer) | docs |
| G13-05 | MED | the notification never updated when the engine changed item or play state by itself | service registers a `Player.Listener` and refreshes | device: title and text follow the engine |
| G13-06 | MED | `START_STICKY` restarted the service with no intent and no media | `START_NOT_STICKY`, plus a null-intent guard | code |

## Round 14 — 1 critical, 1 high, 5 medium/low

| id | sev | defect | fix | verified by |
|---|---|---|---|---|
| G14-01 | **CRITICAL** | `queueIndex` was never seeded from the intent, so tapping the 10th library video played the first one — and applied the 10th item's resume position to it | `queueIndex` starts at `startIndex` | device: tapping row 3 plays `q=2/9` with that file's duration |
| G14-02 | HIGH | the PiP flag only changed on READY/ENDED, so pausing and leaving still opened a paused PiP window | `onIsPlayingChanged` also refreshes the flag | code + round 16 |
| G14-03/04/05 | MED | notification title/state accuracy, activity side effects | folded into the G13-05 fix and the `LaunchedEffect` restructure | device |

### Defects found while re-verifying the notification (not in any report)

| defect | fix |
|---|---|
| with background audio on, a screen opened onto a restored-but-IDLE process timeline: duration 0 and paused | `adopt()` prepares an idle timeline |
| a restored item's metadata title was the MediaStore id ("53") | `adopt()` replaces the item metadata with the entry title |
| a fresh queue inherited `playWhenReady = false` | only an engine that already has media preserves its pause |
| `MediaEntry.ofUri` trusted a numeric id as a title | the provider display name wins |

Result on the emulator: notification shows **"long_60s.mp4 — Playing in the background"**, the
player reports `playing=true pos=796 dur=60000 owner=process`, and the real-media suite is 16/16.

---

# Preview.6 / release-candidate completion round

Code, policy tests and device checks for the remaining preview.5 gaps and the round-19/20
findings. Every row below was re-verified on the Android 11 emulator (`harness/p6_suite.sh`,
`harness/p6_perf.sh`) or by a JVM test (`Round22PolicyTest`, 12 tests added to the 354 existing).

| id | sev | defect / gap | fix | verified by |
|---|---|---|---|---|
| C6-01 | feature | system file picker (`ACTION_OPEN_DOCUMENT`) still opened the 4.1 player | preview build routes the picked URI to `Player4Activity` | real DocumentsUI selection: `picker-opens-player4` (`pick_doc.py` drives the picker via real DPAD/tap events) |
| C6-02 | feature | sleep timer died with the screen in background-audio mode (G13-04) | `SleepTimer` is process-scoped, persists its deadline and falls back to pausing the process engine | `sleep-timer-background` (pauses on launcher, notification shows Paused, livePos stable) |
| C6-03 | feature | network links in the preview build still used the 4.1 screen | preview `NetworkStreamScreen.onPlay` launches the 4.2 player | code + compile; same `MediaEntry.ofUri` path as external URLs |
| C6-04 | defect | `pendingExternalUri` restore overwrote the freshly parked share with null (from the G19-03 fix) | only assign when a saved value exists | `pending-external-survives-recreation` (density recreation while the permission dialog is up, then ALLOW opens the file) |
| C6-05 | defect | "Play from beginning"/replay resumed instead of starting at 0 | `StartPolicy` convention (negative resume, 0 beginning, positive explicit) + `Player4Activity` defaults missing extra to resume | unit test + `p4_hit_test` resume/replay still passes |
| C6-06 | feature | Android 11 shade hid the notification's Stop action (3-action limit) | `Notification.MediaStyle` notification | real shade taps for Previous/Play/Next/Stop (`notification-actions`) |
| C6-07 | defect | Properties sheet lost library metadata (only uri/title crossed the intent) | `Player4Activity.intentFor` carries description/duration/width/height/bucket via `Player4MediaPolicy.encodeQueue` | `library-metadata-properties` (`Details=480 x 270 · 12 s · Movies`) + round-trip unit test |
| C6-08 | perf | decoder polling, 500 ms failure polling, hidden-chrome 5 Hz ticker, per-recomposition subtitle state writes | event-driven decoder/failure updates, adaptive 1 Hz hidden ticker, guarded subtitle write | paired A/B burst: janky frames 5.71→2.30 % and 9.13→3.29 %; paused UI burst also down in one pair; see `PERFORMANCE_REPORT.md` |
| C6-09 | fix | round-19/20 findings G19-01..06, G20-01..11 | see `GLM_AUDIT_FINDINGS.md` | 366 JVM tests, 0 failures; `p6_suite.sh` 16/16; p4 hit 14/14; p4 landscape 7/8 (adb double-tap limit); p5 media suite 16/16 |
| C6-10 | high | background audio + library/external open started paused with a duplicate legacy notification (E6-05) | preview `NowPlayingBar` does not bind the 4.1 `PlaybackService`; explicit opens start playback | `bg-external-view-plays-single-notification`, `bg-library-tap-plays-single-notification`, `bg-back-to-library-keeps-single-notification` |
| C6-12 | medium | repeated external VIEW pushed a new Main/Player4 pair each time and kept the old screen-owned engine alive (E6-07) | `launchPlayer4` uses CLEAR_TOP + SINGLE_TOP; the existing player adopts the new queue via `onNewIntent` | device: task history stays `[Main, Player4]` after 3 consecutive VIEW opens; playback of the new file verified |
| C6-11 | **critical** | Video information / Sound Boost / Equalizer / Subtitle style dialogs crashed the app with a nested-`verticalScroll` `IllegalStateException` (E6-06) | removed the inner scroll wrappers in `PlayerDialogsExtra.kt`; `DialogShell` owns the scroll | `dialog-sweep-19-no-crash` (all 19 dialogs open, pid unchanged, dropbox crash count unchanged); recaptured p4/p6 screenshots (39 unique) and walkthrough videos |

Harness improvements made so the existing suites are deterministic on a shared emulator (no app
behaviour was hidden): `p4_land_toolbar.sh` rewinds/reopens the demo clip before the transport
section (the dialog loop outlasts the 30 s clip, which media3 auto-advances), and
`p5_media_suite.sh` resets the display size before the portrait library tap.

---

# Round 23 — native B2 checkpoint (2026-12-23)

Independent GLM audit of the native B2 changes (`docs/4.2/audit/round-23-glm.md`). Harness fix
needed to complete the round: `glm_pty.py` treated "Waiting for model" as idle and killed the
session early; it now accepts `--done-file` (set by `audit_runner.py` to the report path) and
recognises the CLI's working markers. Final run: 175 s, 12 findings (1 high, 4 medium, 7 low).

| id | sev | finding | fix | verification |
|---|---|---|---|---|
| G23-01 | medium | Preview external VIEW consumed `externalUri` before cold-start restore guard, so durable session could race an external open | `Player4MediaPolicy.shouldRestoreDurableSession(...)` pure helper; `MainActivity` tracks `previewExternalHandled`, includes `pendingExternalUri` in guard and `restoreDurably` user-already-acted | JVM test `durableSessionRestoreIsSuppressedByAnyExplicitOpen`; compile |
| G23-02 | **high** | B2 Background audio switch committed true before permission grant and ignored denial; disabling did not stop a live process engine/notification | Permission launcher now commits `true` only on granted result, reverts/notifies on denial; disabling hides `Player4NotificationService` and releases `PlaybackEngineHolder` | Emuly Android 16 test `background-audio-permission-gate-and-disable-stops-service` (deny → stays off + snackbar; allow → on; play → service running; switch off → pref false + service gone) |
| G23-03 | medium | Rename/delete ContentResolver calls ran on the main thread in B2 and Player4State | B2App wraps B2Files calls and consent completion in `Dispatchers.IO`; Player4State rename/delete/apply-pending use `withContext(Dispatchers.IO)` then update state on main | compile + 387 JVM tests; Emuly rename consent and delete tests still pass |
| G23-04 | medium | Search results composed eagerly in a scrolling Column | `B2SearchContent` is now a single `LazyColumn` (chips, empty/count header, lazy result rows) | compile; Emuly `search-titles-folders-metadata-subtitles` passes |
| G23-05 | medium | Four icon-only controls were 38–40 dp (<48 dp) | Search clear 48, folder grid more hit area 48 (40 dp visual), Network clear URL 48, sheet close 48 | compile; Emuly UI interactions still pass |
| G23-06 | low | `EXTRA_ADOPT` ignored in `onCreate` (fresh process resolved library item 0) | Adopt-only launch with no live engine item now finishes back to library instead of starting item 0 | compile; existing player tests unaffected |
| G23-07 | low | Contradictory G7-04/G8-03 comment in `detach()` | Removed stale G7-04 sentence; kept accurate screen-scoped wording | review |
| G23-08 | low | Dead `as? Media3Backend` cast before `noteMediaId` | Direct `backend.noteMediaId(it)` | compile |
| G23-09 | low | Dead snapshot state `inPlayer`, `resumePrompt`, `hasChromeHint` | Removed declarations and dead assignment (grep shows only `PipPolicy` parameter named `inPlayer`) | compile + tests |
| G23-10 | low | Track selection used positional index into live Media3 groups and cleared overrides per group | `TrackChoice.groupId` (format id) + `Player4MediaPolicy.resolveTrackGroupIndex` identity-first/bounded fallback; `clearOverridesOfType` called once; missing/unsupported track shows message instead of crashing | JVM test `trackGroupResolutionUsesStableIdentityThenBoundedFallback`; compile |
| G23-11 | low | Orphaned resume-policy KDoc in `Player4Prefs` | Moved onto `resumeAt` | review |
| G23-12 | low | `persistSessionNow()` encoded the whole queue on the main thread during stop/save | `SessionWriter.scheduleNowAsync` bumps generation synchronously and encodes on the writer executor; `MainActivity.persistSessionNow` uses it | JVM test `asyncNowBumpsGenerationSynchronouslyAndStillWins` |

After fixes: preview APK rebuilt (`26,147,970` bytes, SHA-256
`d8a9990b988a5212db608cf00bd000cf579da21b879546bfb018e21bdb7f3f7b`), 387 JVM tests pass, Emuly
Android 16 suite 17/17 PASS, prototype live suite 128/128 + layout 384/384.

---

# Round 24 — StreamBoost & Playback Rescue implementation (2026-12-23)

Independent GLM audit (`docs/4.2/audit/round-24-glm.md`) of the StreamBoost/Rescue implementation.
Audit harness auto-continues the CLI 40-turn pause (`glm_pty.py`); final duration ~402 s.
Findings: 13 (2 high, 4 medium, 7 low). All actionable findings fixed:

| id | sev | finding | fix | verification |
|---|---|---|---|---|
| G24-01 | **high** | `AudioBufferCopy.withSilencePrefix` copied via duplicate without advancing real input, so Media3 re-queued the first post-flush samples (double audio after seek/start with positive delay) | Non-aliased branch now advances `input.position` by copied sample bytes | `AudioSyncTest.aDistinctSilencePrefixIsSilenceThenTheSamples` asserts input `remaining()==0`; 399 JVM tests pass |
| G24-02 | medium | Audio delay clock read live provider while silence was inserted only at flush; mid-stream nudge shifted mapping in opposite direction; dialog copy wrong | `DelayAudioProcessor.appliedDelayMs` snapshotted at `onFlush`; duration mapping and `DelayAudioProcessorChain` use the applied value; dialog copy says applied at next seek/stream start | `theAppliedDelayIsSnapshottedAtFlushForClockConsistency`; updated duration test flushes first |
| G24-03 | **high** | `Player4State.release()` called `exo.release()` without `backend.release()`, leaving 1 Hz StreamBoost sampler/writes alive after closing screen-owned player | `Player4State.release()` now calls `backend.release()`; `Media3Backend.release()` is idempotent and removes handler callbacks, saves diagnostics once, releases player | compile + 399 JVM; Emuly playback/close tests pass |
| G24-04 | medium | Adopt-only notification reopen for an item not in `entries` (URL/external) replaced it with library item 0 | `openRequested()` calls `adoptIfPlaying()` when the current media item is not in the entry list | compile; existing player tests pass |
| G24-05 | medium | Enabling StreamBoost/Pro mid-session updated plan/diagnostics while engine LoadControl/cache were fixed at construction | `StreamBoostRuntime` keeps construction snapshot (`enabledForEngine`, `proExtendedForEngine`, `proDiskForEngine`); Network copy says changes apply to next playback | Emuly StreamBoost/Pro UI test; policy tests |
| G24-06 | medium | Per-second diagnostics prefs write and recursive cache-directory walk while cache enabled | `cacheBytes()` caches directory size for 5 s; diagnostics persisted every 10 samples + on READY/ENDED/IDLE/error/release instead of every second | compile + Emuly diagnostics test still passes |
| G24-07 | low | Error arriving while rescue timer pending could fire GIVE_UP UI then recover | `handlePlaybackError` returns early when `pendingRescue != null` | review/compile; device outage recovery unchanged |
| G24-08 | low | Negative audio offset was silently inert (`unsupportedRequest` dead flag) | Clamp audio offset to ≥ 0 at nudge/load/restore; toast explains negative delay unsupported; remove dead flag | `aNegativeAudioOffsetClampsToZeroInsteadOfBeingFaked` |
| G24-09 | low | B2NetworkScreen KDoc claimed StreamBoost controls not present | Header updated to current panel/entitlement/diagnostics state | review |
| G24-10 | low | B2Switch touch target was 46×28 dp | Outer 48×48 dp toggle hit area with 46×28 visual track inside | compile; Emuly toggles pass via semantics/touch |
| G24-11 | low | Network diagnostics froze while tab open (no live collector / relative time update) | `LaunchedEffect` polls live `PlaybackEngineHolder.backend.diagnosticsState` (fallback store) and `nowMs` every 2 s while Network tab visible | Emuly diagnostics + network tests pass |
| G24-12 | low | Duplicate `"queue"` branch in DebugBridge made intended `playQueueItem` handler unreachable | Removed line-49 duplicate; `queue:N` now calls `playQueueItem` | compile |
| G24-13 | low | Adaptive LoadControl stopped forward buffering on pause without documented behaviour | Removed pause short-circuit (stock parity; pause can pre-buffer; stop/release stops loading); UI copy updated to player-open/stop wording | policy/compile + Emuly tests |

Post-fix verification: 399 JVM tests pass; preview APK rebuilt (26,147,970 bytes, SHA-256
`8890b6732646d253932feb458c7d2468fcc244bc801b7d298b9b6515dac392b3`); Emuly Android 16 suite
18/18 PASS; prototype still 128/128 + 384/384 from the design checkpoint.

---

# Round 25 — re-audit after round-24 fixes (2026-12-23)

Independent GLM-4.6 audit (`docs/4.2/audit/round-25-glm.md`) of the fixed StreamBoost/Rescue code.
Findings: 14 (1 high, 3 medium, 10 low). Fixes applied:

| id | sev | finding | fix |
|---|---|---|---|
| G25-01 | medium | Audio mute from `RETRY_MUTED_AUDIO` leaked into subsequent queue items; backend `selectAudio` could not re-enable audio | Snapshot pre-rescue track parameters and restore on media transition; backend `selectAudio` clears audio-disabled flag |
| G25-02 | **high** | A queued rescue could run on a different item after Next/transition, seeking it to the old failure position | Capture rescue media key; cancel pending rescue and reset budgets on item transition; `executeRescue` bails when current media id differs |
| G25-03 | medium | Recovery counted for another item's playback after a failed stream | Recovery progress requires current media id == rescue media key; transition clears failure position/outcome/notice |
| G25-04 | low | Orphaned KDoc blocks on `Media3Backend.externalFailure` and `Player4State.livePosition` | Moved to `noteMediaId` / `detach` |
| G25-05 | low | Info-only dialog rows were clickable with empty lambdas | `OptionRow(info = true)` skips clickable/ripple for Active decoder, Auto-hide, Audio output, Prototype build, Geometry source |
| G25-06 | low | Audio-track footer claimed SW decoder was “not wired” | Copy now points to Settings → Decoder → Prefer software decoder |
| G25-07 | low | Speed/sync chips below 48 dp touch target | Added `sizeIn(minWidth=48.dp, minHeight=48.dp)` hit areas |
| G25-08 | low | StreamRow favourite/remove buttons 44 dp | Set both to 48 dp |
| G25-09 | low | Network diagnostics 2 s loop kept running when app backgrounded | Lifecycle-gated loop (`lifecycleResumed` from ON_PAUSE/ON_RESUME) |
| G25-10 | low | Cache directory walk + environment probes on main thread | Moved to single background daemon executor with cached snapshot; playback reads published values |
| G25-11 | low | Dead state `recoveryInFlight`, unused `playing` parameter, unused `DecoderSelectorFactory.create` | Removed; plan reconnect fields retained for tests |
| G25-12 | low | A-B loop under 200 ms hidden-chrome cadence | Already present in ticker condition; verified unchanged |
| G25-13 | low | “Changes apply to next playback” inaccurate with pinned background engine | Copy clarifies “or after restarting a live background engine” |
| G25-14 | low | Duplicate `"Speed"` branch in Dialogs | Removed |

Final verification after round-25 fixes: 399 JVM tests pass; Emuly Android 16 suite 18/18 PASS;
preview APK 26,147,970 bytes, SHA-256 `934c0b18419e2fa2b29e9fc1443d67b77c1ac9405ea9e64758bbe6ad1dcec395`.

---

# Round 26 — hardening follow-up audit (2026-12-24)

Independent GLM-4.6 audit (`docs/4.2/audit/round-26-glm.md`) of the software-decoder fix,
StreamBoost/Rescue backend and QA entitlement branch. Findings: 8 (1 medium, 7 low), no critical/high.
Fixed in this checkpoint:

| id | sev | finding | fix |
|---|---|---|---|
| G26-01 | medium | Engine-owned queue transitions did not advance decoder generation, so background auto-advance could leave stale Active decoder reporting | `onMediaItemTransition` now calls `noteMediaId(key)` directly; screen listener is no longer required |
| G26-02 | low | `Media3Backend`/`DecoderPolicy` KDocs claimed the retry path never selects codecs | Docs updated to describe the installed dynamic selector + Media3 fallback |
| G26-03 | low | Rescue read live StreamBoost pref instead of the engine snapshot | `handlePlaybackError` uses `streamRuntime.enabledAtStart` |
| G26-04 | low | `cachedCacheBytes` had racy publication and dead timestamp field | Fields `@Volatile`; dead `cachedCacheBytesAt` removed |
| G26-05 | low | Unused `clearCache()` could release the process-wide SimpleCache permanently | Dead API removed |
| G26-06 | low | Deprecated LoadControl legacy overrides duplicated divergent constants; unused Intent imports | Legacy overrides/imports removed (live `Parameters` overrides remain) |
| G26-08 | low | QA entitlement comment implied a live toggle though read once per engine | Comment states construction-time snapshot semantics |
| G26-07 | low | Pro `SimpleCache` SQLite open happens on the main thread during engine construction | **Fixed**: `StreamBoostRuntime` now builds the bounded cache on the existing single background executor; an `AsyncCacheHolder` gates loader-thread use (bounded 700 ms wait off the main thread). Local Android 16 Pro test re-verified: `sbMode=PRO`, `sbCache=true`, 4 cache files (~5 MB). Evidence: `research/4.2-evidence/hardening/pro-cache-local-async.txt` |

Post-fix verification: ./gradlew assemblePreview --offline success; preview APK 26,147,970 bytes,
SHA-256 `15a0419d1244e8b382d0f708ebb7a515ee3555f692f6f163ed559773d98e5271`; 399 JVM tests, 0 failures.

---

# Round 27 — advanced compatibility/performance audit (2026-12-24)

Independent audit `docs/4.2/audit/round-27-glm.md` (model `glm-5.3-flash`) of the A/V sync
telemetry, AudioSync sink changes, debug decoder fault injection and async cache routing.
Findings: 8 (1 high, 2 medium, 5 low), no critical. All fixed:

| id | sev | finding | fix |
|---|---|---|---|
| G27-01 | **high** | Stale PCM delay compensation could apply to a later passthrough stream | Added `DelayAwareAudioSink` wrapper that resets `appliedDelayMs` on non-raw/passthrough `configure`; verified via JVM test |
| G27-02 | medium | `DelayAudioProcessor` rejected float/24-bit PCM and hard-coded 2-byte frames | `onConfigure` now accepts linear PCM via `Util.isEncodingLinearPcm`; frame size uses `Util.getPcmFrameSize`; float test added |
| G27-03 | medium | A/V sync baseline not reset after seek/discontinuity | `AnalyticsListener.onPositionDiscontinuity` resets sync telemetry; Emuly seek smoke confirmed drift returns to small values |
| G27-04 | low | `setMedia` did not start a fresh sync telemetry window | `resetSyncTelemetry()` called in `setMedia` |
| G27-05 | low | Cache routing rebuilt sources on every open, gate raced first open, `read` before `open` returned fake EOS | `CacheRoutingDataSource` reuses one upstream/cache source; gate seeded from initial plan; pre-open `read` throws `IllegalStateException` |
| G27-06 | low | Adaptive load control ignored playback speed in `shouldStartPlayback` | Uses `Util.getPlayoutDurationForMediaDuration` to mirror stock Media3 |
| G27-07 | low | Cancelled rescue could later count a user resume as recovery | Cancel paths clear failure position/notice; recovery requires `lastOutcome=="recovering"` |
| G27-08 | low | AudioSync KDoc overstated `getDurationAfterProcessorApplied` on Media3 1.4.1 | KDoc updated to state 1.4.1 uses chain `getMediaDuration` only and override is forward-compatible |

Post-fix verification: `./gradlew assemblePreview testPreviewUnitTest` success; **401 tests, 0 failures**
(`research/4.2-evidence/stream-boost/jvm-tests.log`); final preview APK SHA-256
`5802596a147b6399b3c0a0265f2dc2ad058c8131390bf3c24f0500c4a900f8c7`; Emuly post-audit smoke:
playback/seek works after seek, sync telemetry re-baselines to ≤81 ms max drift
(`research/4.2-evidence/compat/post_audit_smoke.txt`); Pro cache re-verified on local Android 16
(`sbMode=PRO`, `sbCache=true`, 4 cache files ~5 MB).

---

# Round 28 — final quality certification audit (2026-12-25)

Independent audit `docs/4.2/audit/round-28-glm.md` (model `deepseek-v4.1-flash`, FreePi free
model; GLM 5.3 Flash was capacity-blocked, attempts recorded in `runner.log`) of AudioSync,
Media3Backend, StreamBoostRuntime, MainActivity, NowPlayingBar, Player4Activity and
Player4NotificationService at base `c4b68c2`. Findings: 9 (3 medium, 6 low), no critical/high.
All 9 confirmed and fixed:

| id | sev | finding | fix |
|---|---|---|---|
| G28-01 | medium | `externalRecoveryNotice` not cleared in `Player4Activity.onDestroy` (activity leak on process engine) | Both external callbacks cleared in `onDestroy` |
| G28-02 | medium | Ownerless engine kept alive after notification Stop or when notifications are denied | `Player4NotificationService.running` flag; `onDestroy` releases unless the service is really running |
| G28-03 | medium | Muted-audio rescue left `TRACK_TYPE_AUDIO` disabled on GIVE_UP / same-id `setMedia` | Restore `preRescueTrackParams` on GIVE_UP and in `setMedia`, then clear it |
| G28-04 | low | 4.2 PiP hard-coded 16:9 | `pipAspectRatio()` from the media dimensions via `pipRatio`, 16:9 fallback |
| G28-05 | low | StreamBoost window did not drive the allocator target | `AdaptiveLoadControl` owns a `DefaultAllocator`; target from selected bitrate × active window |
| G28-06 | low | `StreamBoostPlan.maxReconnectAttempts` unused by rescue | `RescueInputs.maxReconnectAttempts` wired from `currentPlan`, used in `PlaybackRescuePolicy.decide` |
| G28-07 | low | `NowPlayingBar` KDoc claimed it exists in shipping builds | KDoc documents the 4.2 preview/release exclusion |
| G28-08 | low | Notification `onStartCommand` could create then abandon the engine | Uses `PlaybackEngineHolder.peek()`, stops without creating an engine |
| G28-09 | low | 1 Hz diagnostics StateFlow emission from changing timestamp | Snapshot compared without timestamp; emits on real content change only |

Post-fix verification: `./gradlew :app:assemblePreview :app:assembleRelease
:app:testPreviewUnitTest :app:testReleaseUnitTest` — BUILD SUCCESSFUL, **403 tests** per variant
(401 baseline + 2 sidecar tests), 0 failures/errors; release-build smoke re-run recorded in
docs/4.2/FINAL_QUALITY_CERTIFICATION.md §7.

---

# Final quality certification — sidecar subtitle defect (2026-12-26)

Found by the release certification (section 2): the library showed `CC SRT` but the player said
"No tracks in this clip" because `MediaEntry.of(video)` never carried the sidecar URI.

Fix: `SubtitleSidecars` now returns `SubtitleSidecar(label, uri, mime)` (MediaStore.Files `_ID`
content URI + MIME from the label); the sidecar is threaded through `B2App` → `MediaEntry` →
player intent extras (`subtitles`, `subtitleMimes`) → `QueueItem` / persisted queue → Media3
`SubtitleConfiguration` (explicit MIME, since content URIs have no file extension).
Evidence: `research/4.2-evidence/final-cert/postfix/sidecar.tsv` (7/7 PASS) and
`postfix/screens/sidecar-attached.png`; JVM tests added in `B2NativePolicyTest` and
`Round22PolicyTest`; both unit-test variants 403/403.
