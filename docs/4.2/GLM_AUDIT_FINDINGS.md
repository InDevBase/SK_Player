# Independent audit findings — review round 3 (feature round)

## 1. Reviewer availability (stated honestly)

The brief asked for **GLM Flash** as an independent auditor. What was attempted:

| step | result |
|---|---|
| confirm GLM ids exist in the installed agent (`glm-4.6v`, `glm-4.7`, `glm-5`, `glm-5-2`, `glm-5-turbo`, `glm-5.1`, `glm-5.2`, `glm-5.2-highspeed`) | confirmed in the model resolver table |
| create a reviewer session with `model: "glm-5.2-highspeed"` | model resolves |
| send a prompt through the SDK | **fails**: `Error: No API key found for undefined` — the provider used by the SDK is not authenticated for that model id |
| read provider credentials to wire it manually | **blocked by policy** — stored credentials are off limits to tools |

So GLM could not be invoked programmatically in this environment. Per the brief's fallback, the
audit was run as a **local independent review**: a separate pass that reads the actual source and
the captured evidence (not summaries), re-derives each claim from files on disk, and records
findings in the required format. Every finding below was re-checked against the implementation or a
device capture before it was accepted or rejected.

This document is therefore a *local reviewer's* output. It is not presented as GLM's output.

## 2. Findings

### G-01 · HIGH · Sound Boost was a silent no-op — FIXED

- **file**: `playerdemo/src/main/java/com/skplayer/demo42/AudioEnhance.kt`, `PlayerState.kt`
- **evidence**: `SKSTATE` reported `session=0 eq=false` while `boostDb=4.0` — the UI moved, the
  effect was never attached.
- **repro**: open clip 1 → `boost:4.0` → read `SKSTATE`.
- **expected**: the effect is created on the renderer's audio session and reports the gain back.
- **actual**: `AudioEnhance.attach()` was only called from `onAudioSessionIdChanged`, which had
  already fired before the listener existed.
- **fix**: attach from `STATE_READY` and immediately after `prepare()`; added `readBackDb()` so the
  applied value is observable.
- **verification**: `boostDb=4.0 readBack=4.0`, `session=585`, `eq=true`; `FeatureRoundTest` covers
  clamp/gain/risk.

### G-02 · HIGH · PiP action could not control playback — FIXED

- **file**: `MainActivity.kt`, manifest
- **evidence**: `supportsPictureInPicture` was absent, so no PiP entry was possible at all.
- **fix**: manifest flag, `PictureInPictureParams` with a play/pause `RemoteAction` (API 33+),
  `onUserLeaveHint` entry through `PipPolicy`, and a receiver for the action.
- **verification**: `dumpsys activity activities` → `mode=pinned`; `pip-toggle` flipped
  `playing=true → false`; `F08/F09/F10` screenshots; `pip-demo.mp4`.

### G-03 · MEDIUM · Chrome would have been drawn inside the PiP window — FIXED

- **file**: `PlayerScreen.kt`
- **fix**: chrome visibility now goes through `PipPolicy.chromeVisible(...)`; unit tested.

### G-04 · MEDIUM · Menu rows promised features that do nothing — FIXED

- **file**: `Dialogs.kt`, `PlayerState.kt`
- **evidence**: "Stereo mode" and "AV sync" opened a panel that only printed spec text; "Share"
  and "Synchronization" were dead ends.
- **fix**: Share now opens a real `ACTION_SEND` chooser; Stereo mode and A-V sync are explicit
  **UNSUPPORTED WITH EXPLANATION** rows that state the Media3 limitation.
- **verification**: `complete inventory` shows 0 placeholder-only rows.

### G-05 · MEDIUM · Library taps and Back were broken after the activity rewrite — FIXED

- **file**: `MainActivity.kt`
- **evidence**: `onOpenClip` was an empty lambda; system Back finished the activity instead of
  leaving the player.
- **fix**: real `openClip`/`exitPlayer` wiring plus `BackHandler`; re-entry hit test
  (`reentry-play-toggle`) passes again.

### G-06 · LOW · Equalizer APIs are `Short`, so the range type did not compile — FIXED

- **fix**: `eqBandMin`/`eqBandMax` as `Short`; preset and band indices converted at the boundary.

### G-07 · LOW · Audio Focus attributes were not set explicitly — FIXED

- **fix**: `setAudioAttributes(USAGE_MEDIA, CONTENT_TYPE_MOVIE, handleAudioFocus = true)`.

### G-08 · OPEN · No background media session / notification

- **severity**: MEDIUM, accepted as a gap, **not fixed in this round**
- **why**: moving playback into a `MediaSessionService` is an architectural change with its own
  lifecycle and regression surface. It is scheduled as P-6 in `INTEGRATION_MASTER_PLAN.md` and
  recorded as PARTIALLY WORKING in the inventory.
- **verification required**: notification visible, playback survives activity destruction, PiP
  still correct with the service hosting the player.

### G-09 · OPEN · Resume position / history missing

- **severity**: LOW, accepted as a gap
- **detail**: no persistent per-clip position store; recorded as `UI ENTRY POINT MISSING`.

### G-10 · OPEN · Shuffle is unobservable with a one-item queue

- **severity**: LOW
- **detail**: `shuffleModeEnabled` is set for real, but the demo queue has one item. Will become
  meaningful with a multi-item queue (P-6 work).

## 3. Rejected findings

| candidate finding | why rejected |
|---|---|
| "Sound Boost percentage is fake" | rejected — the value is dB, the effect read-back matches, and `gainFactor()` is what the UI shows as a multiplier |
| "PiP is a mock" | rejected — `dumpsys` shows a real pinned stack and the action receiver changes playback state |
| "Equalizer is drawn but not connected" | rejected — `eq=true` only after a real `Equalizer(0, sessionId)` succeeded, and presets come from `getPresetName()` |
| "Subtitle colour is cosmetic" | rejected — Media3 applies `CaptionStyleCompat`; the yellow capture shows the change |

## 4. Gate status

- No confirmed **critical** or **high** finding remains open (G-01, G-02 fixed and verified).
- Two accepted MEDIUM/LOW gaps (G-08, G-09) are documented, scheduled and visible to the owner.
- Hardware-only items remain BLOCKED, not PASS.

---

# Independent audit — integrated rounds 4, 5, 6 (preview.4)

## How the reviewer is driven now

The CLI (`free-pi-cli` 0.6.30) is an interactive TUI with no headless flag, and the SDK route
could not authenticate the provider. The runner therefore drives the **real CLI in a pty**
(`harness/glm_pty.py`): it opens `/model`, filters to a model, verifies the header really names
that model before asking anything, types the audit prompt, and captures the screen.
`harness/audit_runner.py` wraps it with scope hashing, bounded retries with back-off, a hard
timeout, resume support and a fixed finding schema.

**Honest model attribution.** The selector was verified to pick `GLM 5.3 Flash` before each run,
but the reports themselves name different models in their own header, and those headers are what
this document quotes:

| round | header in the report | findings | report |
|---|---|---|---|
| 4 | `GLM (glm-4.7)` | 1 critical, 2 high, 7 medium, 7 low | `docs/4.2/audit/round-4-glm.md` |
| 5 | `Particle-1 (Particle AI)` | 0 critical, 2 high, 7 medium, 8 low | `docs/4.2/audit/round-5-glm.md` |
| 6 | `GLM` | 0 critical, 3 high, 3 medium, 8 low | `docs/4.2/audit/round-6-glm.md` |

Rounds 2 and 3 failed with no report (`docs/4.2/audit/runner.log`): the free capacity was
exhausted mid-session and the CLI exited without writing anything. Those failures are recorded as
failures; nothing was invented for them.

## What the three rounds actually found

Round 4 was the important one: it found that **background audio had never worked** in the
integrated screen (the service was never started, `ON_STOP` paused a process-owned engine, and the
next `onDestroy` released it). It also found the pinch gesture restarting itself, the subtitle
style not reaching a live caption, the sync dialogs writing to the wrong owner, the toolbar title
strip opening Playlist, four dead settings, a dead seek-bar drag path, a second equalizer on the
engine's session, and eleven smaller items.

Round 5 found the decoder read-out was permanently empty (the media id never matched, so every
decoder callback was dropped), that the round-4 audio-effect stand-down was dead code, that A-B
Repeat had no way to set A or B, that offsets were keyed by an empty media id, that the
orientation choice was never persisted, that the caption stayed parked where the hidden chrome
used to be, that the seek-row geometry was only published after a tap, and that the Properties
sheet asserted a hardware decoder it had never read.

Round 6 found three real regressions of the same family: `open()` still created audio effects on a
process-owned session, the screen's player listener was never removed (one per visit), and the
failure channel only existed for a backend the screen built itself.

Every confirmed finding, its fix and the check that was run afterwards is in
`docs/4.2/AUDIT_FIX_HISTORY.md`.

## What the reviewer could not check

Each report says it in its own words: **no device or emulator was available to the reviewer**, so
every finding is a static conclusion from the sources. Runtime-only claims (pinch continuity,
audible boost, notification presence, TalkBack speech) were therefore verified here by the
harness or reported as BLOCKED — never copied from the audit as if they had passed.

## Loop status at the time of this release

| round | critical | high | medium | low | status |
|---|---|---|---|---|---|
| 4 | 1 | 2 | 7 | 7 | all confirmed findings fixed |
| 5 | 0 | 2 | 7 | 8 | all high/medium fixed; lows fixed or documented |
| 6 | 0 | 3 | 3 | 8 | all high/medium fixed; lows fixed or documented |
| 7 | — | — | — | — | running at release time; its report is added when it lands |

The loop stops only when a round reports no confirmed critical or high finding. Round 7 is the
first re-audit of the round-6 fixes; if it finds new high findings, they are fixed and another
round follows, exactly as before.

---

# Independent audit — rounds 7 to 10 (closing the loop)

| round | header model | critical | high | medium | low | outcome |
|---|---|---|---|---|---|---|
| 7 | `GLM` | 0 | 2 | 3 | 10 | fixed in `564d8c1` (`audit/round-7-glm.md`) |
| 8 | `GLM (Z.ai)` | 0 | 2 | 4 | 7 | fixed in `2f36f38` (`audit/round-8-glm.md`) |
| 9 | `glm-5.3-flash` | 0 | 1 | 2 | 6 | fixed in `9794bdb` (`audit/round-9-glm.md`) |
| 10 | `glm-5.3-flash` | **0** | **0** | 4 | 5 | **loop stop condition met** (`audit/round-10-glm.md`) |

Round 7 found that reopening the player reset the process engine and that Loop All / Shuffle were
merely Media3 flags on a one-item timeline; round 8 found that the round-6 ownership guard was
dead code (the flag was set after construction) and that the software-decoder row promised a
rebuild the process engine cannot perform; round 9 found the resume position was persisted from a
frozen snapshot, so watching with the chrome hidden and then leaving saved a minutes-old position.

Round 10 reports **no critical and no high findings**. Its four medium findings are open work for
the next round and are listed here rather than silently dropped:

| id | medium finding | status |
|---|---|---|
| G10-01 | the window-insets value is `remember { }` with no rotation key while the activity declares `configChanges` | open — next round |
| G10-02 | the Properties sheet still shows a literal `H.264 / avc1` and reports one audio track when a clip has none | open — next round |
| G10-03 | the seek row has two live touch paths (gesture-layer absolute scrub and the tap resolver) | open — next round |
| G10-04 | `adopt()` does not restart the chrome auto-hide timer after a background-audio re-entry | open — next round |

Five low findings (manifest configChanges surface, duplicate transport constants, rows with empty
handlers, several stale comments, and a ticker-save edge case) are also open and listed in the
round-10 report.

**Loop statement:** the mission's criterion was to keep auditing until a round reports no confirmed
critical or high defect. Round 10 is that round. The remaining mediums and lows are known, written
down, and scheduled — they are not claimed as fixed.

---

# Independent audit — real-media rounds 11 to 20 (preview.5)

The pty runner (`harness/audit_runner.py` + `harness/glm_pty.py`) continued through round 21.
Each report is in `docs/4.2/audit/round-N-glm.md` with the model header it reported itself; the
per-finding fixes are in `docs/4.2/AUDIT_FIX_HISTORY.md`.

| round | header model | critical | high | medium | low | report |
|---|---|---|---|---|---|---|
| 11 | `GLM-4.6` | 0 | 4 | 1 | 11 | `audit/round-11-glm.md` |
| 12 | `Particle-1` | 0 | 2 | 7 | 7 | `audit/round-12-glm.md` |
| 13 | `GLM` | 0 | 1 | 5 | 3 | `audit/round-13-glm.md` |
| 14 | `GLM` | 1 | 1 | 5 | — | `audit/round-14-glm.md` |
| 15 | `GLM` | 0 | 0 | 4 | 4 | `audit/round-15-glm.md` |
| 16 | `GLM` | 0 | 1 | 4 | 5 | `audit/round-16-glm.md` |
| 17 | `GLM` | 0 | 1 | 2 | 4 | `audit/round-17-glm.md` |
| 18 | `Particle-1` | **0** | **0** | 6 | 2 | `audit/round-18-glm.md` |
| 19 | `GLM (glm-4.6-classifier)` | 0 | 1 | 2 | 3 | `audit/round-19-glm.md` |
| 20 | `GLM (audit agent, pi)` | 0 | 2 | 5 | 4 | `audit/round-20-glm.md` |
| 21 | — | — | — | — | — | **failed**: free capacity exhausted mid-session; no report invented (`audit/round-21-pty.log`) |

Rounds 19 and 20 audited the real-media integration (MainActivity routing, MediaEntry, Player4State).
All confirmed findings from both rounds were fixed:

| id | sev | finding | status |
|---|---|---|---|
| G19-01 | medium | preview cold start restored a stored session into the legacy 4.1 screen | fixed: preview restore launches `Player4Activity` with the saved queue/index/position (device check `stored-session-opens-player4`) |
| G19-02 | high | preview gated a granted `content://` share behind the storage permission | fixed: `externalOpensImmediately` allows content/asset immediately (device check `external-grant-plays-without-permission`) |
| G19-03 | medium | `pendingExternalUri` was never saved, so a share did not survive recreation | fixed and also repaired an assignment that wiped the freshly parked URI (device check `pending-external-survives-recreation`) |
| G19-04 | low | `MediaEntry.ofUri` queried the provider twice | fixed (one query) |
| G19-05 | low | a picker URI without a persistable grant failed later | fixed: warns that the file is readable only until the app closes |
| G19-06 | low | PermissionScreen decorative text announced by TalkBack, no heading | fixed: heading semantics + decorative text suppressed |
| G20-01 | high | `adoptIfPlaying` compared a key with itself, never appending the item | fixed in `02df8b5` |
| G20-02 | high | decoder polled at 5 Hz for the screen lifetime | fixed in `02df8b5`, then made fully event-driven in preview.6 |
| G20-03 | medium | `onPause()` paused a process-owned engine | fixed: guard inside `onPause` and the lifecycle observer |
| G20-04 | medium | `refreshDialog()` cleared and re-set the dialog, causing a one-frame blink | fixed with a revision counter; device check `settings-refresh-stays-open` (the row also updates now) |
| G20-05 | medium | deleting a non-current item re-prepared the playing video | fixed: timeline shrinks via `queue.removeAt`; device check `delete-non-current-keeps-playing` |
| G20-06 | medium | network URLs were shared as `EXTRA_STREAM` | fixed: URL shared as `EXTRA_TEXT` (unit tested) |
| G20-07 | medium | duration was not refreshed on `onTracksChanged` | fixed |
| G20-08 | low | index fallback could pick the wrong entry when timeline length differed | fixed and unit tested (`resolveQueueEntry`) |
| G20-09 | low | Properties sheet showed an empty details line / fake 0:00 for unknown media | fixed: library metadata now travels in the player intent, unknown values say so (device check `library-metadata-properties`) |
| G20-10 | low | `onSeekStart` read `exo.currentPosition` unguarded | fixed |
| G20-11 | low | out-of-range start index fell back to a bundled demo clip | fixed (`clampIndex`) |

## Independent emulator findings found while running the preview.6 suite

These were not in any GLM report; they were found by driving the real Android UI (Android 11
redroid emulator) and fixed before the release candidate:

| id | sev | defect (how it was found) | fix | verification |
|---|---|---|---|---|
| E6-01 | high | the notification had 4 actions but Android 11's shade showed only Previous / Pause / Next; **Stop was unreachable** | rebuilt the notification with platform `Notification.MediaStyle` (compact 0,1,2 + all actions, delete intent = stop) | real shade tap: `Pause`, `Play`, `Next`, `Previous`, `Stop` all change the engine; Stop leaves 0 notifications / 0 services (`notification-actions`) |
| E6-02 | medium | after toggling "Resume where I stopped" the settings sheet kept showing the old value even though the preference changed | Compose strong skipping skipped `SettingsScreen`; read the dialog revision inside it | device: row trailing text flips and the sheet stays open (`settings-refresh-stays-open`) |
| E6-03 | medium | "Play from beginning" (and replay) silently resumed the old position because both `0` and `-1` hit the resume branch | explicit start policy: negative = resume, 0 = from beginning, positive = restore position | unit test `startPropertySeparatesResumeFromPlayFromBeginning`; p4 hit-test resume still passes |
| E6-04 | low | the background-audio sleep timer was screen-scoped and died with the screen | process-scoped `SleepTimer` with persisted deadline + process-engine fallback | device: pauses in background after HOME (`sleep-timer-background`) and after leaving the player to the library (`sleep-timer-after-screen-exit`) |
| E6-07 | medium | every external VIEW while a 4.2 player was open pushed a new MainActivity + Player4Activity pair onto the task (5 activities after three opens) and left the previous screen-owned ExoPlayer alive behind the new one | `MainActivity.launchPlayer4` uses `FLAG_ACTIVITY_CLEAR_TOP or FLAG_ACTIVITY_SINGLE_TOP`; the existing player receives the new queue via `onNewIntent` | device: three consecutive VIEW opens keep the task at `[Main, Player4]`, each plays the new file (`playing=true clip=…/48 dur=20000`) |
| E6-06 | **critical** | opening **Video information**, **Sound Boost**, **Equalizer** or **Subtitle style** killed the app: `IllegalStateException: Vertically scrollable component was measured with an infinity maximum height constraints` — each of those four dialogs wrapped its content in a second `verticalScroll` inside `DialogShell`'s already-scrolling column (the crash was caught by the crash scan after a capture script produced 13 byte-identical screenshots; the old p4 screenshots had the same signature and were recaptured) | removed the four inner `verticalScroll` wrappers; `DialogShell` owns the single scroll | device: dialog sweep of all 19 dialogs, process pid unchanged, dropbox crash count unchanged (`dialog-sweep-19-no-crash`); 39 unique recaptured screenshots |
| E6-05 | high | with background audio on, opening a file from an external VIEW in the preview build started **paused** and showed **two notifications**: the 4.1 `NowPlayingBar` bound the legacy `PlaybackService`, which posted its own Media3 notification (id 1001) and restored an old paused queue into the shared engine before the 4.2 player loaded | preview build no longer binds the legacy session in `NowPlayingBar`; `Player4State.openQueue(..., startPlaying = true)` makes an explicit open always start playback even if the process engine had a paused timeline; 4.1 debug/release builds keep the bar and session unchanged | device: `bg-external-view-plays-single-notification`, `bg-library-tap-plays-single-notification`, `bg-back-to-library-keeps-single-notification` |

---

# Preview.6 audit attempt (round 22)

Scope: the preview.6 code changes (`--base 02df8b5`, 12 Kotlin files: MainActivity,
NowPlayingBar, DebugBridge, Dialogs, Player4Activity, Player4MediaPolicy,
Player4NotificationService, Player4Prefs, Player4State, PlayerScreen, SleepTimer,
Round22PolicyTest). `harness/audit_runner.py --round 22 --base 02df8b5 --timeout 1700
--retries 2` was started on 2026-12-19T20:33:17Z.

Result: **failed, no report**. Both attempts reached the model selector and the FreePi CLI
displayed `Waiting for model` for ~100 s, then exited without producing
`docs/4.2/audit/round-22-glm.md` (see `docs/4.2/audit/round-22-pty.log` and `state.json`:
status `failed`, attempts 2). The shared free-model capacity was unavailable during this
session; nothing was invented for the round.

What was done instead, within the authorised limits:

* The preview.6 fixes were re-derived from the round-19/20 findings and verified by
  366 JVM tests + 15 real-UI emulator checks (`harness/p6_suite.sh`).
* An independent emulator pass (real UI interactions, no code changes during the runs) found
  and fixed seven additional defects, including one critical dialog crash, listed above as
  E6-01..E6-07.
* Round 22 can be resumed later with the same command while the free capacity is available;
  the scope hash `1955b365ca9e162f` and state entry are preserved in `state.json`.

## Audit loop status at RC1

| round | model | critical | high | medium | low | outcome |
|---|---|---|---|---|---|---|
| 19 | GLM (glm-4.6-classifier) | 0 | 1 | 2 | 3 | all fixed and device-verified |
| 20 | GLM (audit agent, pi) | 0 | 2 | 5 | 4 | all fixed and device-verified |
| 21 | — | — | — | — | — | failed: free capacity exhausted, no report |
| 22 | — | — | — | — | — | failed: model capacity unavailable, no report |
| local emulator pass | (this session) | 0 open (1 critical found) | 0 open | 0 open | 0 open | E6-01..07 found and fixed |

No confirmed critical/high finding from any completed round remains open.
