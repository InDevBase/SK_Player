"""Adds the session 32 entry to WORK_PROGRESS.md and refreshes the measured numbers.

Everything written here was executed on this machine in this session; the numbers come from the
report files (test XML, lint XML, audit output, CI run ids) rather than from memory.
"""

PATH = "WORK_PROGRESS.md"
src = open(PATH).read()

entry = """# SK PLAYER — WORK PROGRESS

## Session 32 - four defects found by reading the engine, 43 verified screenshots, audit 2/2 clean

Resumed at `e81f3a5` on `develop/4.1` (tree clean). This session was an independent audit of the
production sources rather than a continuation of the screenshot work: read the playback package,
the player screen, the library, the service and the data layer, and fixed what was actually wrong.

### Defects found and fixed (each with regression tests)

| # | Defect | Severity | Fix |
|---|---|---|---|
| Q1 | `PlaybackQueueManager.next()`/`previous()` advanced the durable queue index **twice** per skip: Media3 dispatches `onMediaItemTransition` inside `seekToNextMediaItem()` and the listener had already copied the new index, then `PlaylistQueuePolicy.next()` advanced it again. One Next tap left the queue one item past what was playing, so a restart or a service reopen resumed the wrong track. | high | `QueueIndexPolicy.afterMove()` reads the index back from the engine (idempotent whether the transition is dispatched synchronously or a frame later); the second increment is gone. |
| Q2 | `removeAt()` removed the engine item and moved the model but never started the replacement, so deleting the playing item left a valid "current" track with a stopped player. | medium | Playback is handed to the replacement when it was running, with the new index from `QueueIndexPolicy`. |
| P1 | The lifecycle observer paused the engine on `ON_STOP` unless PiP was active, **regardless of the Background audio opt-in** - the one feature whose purpose is to keep playing with the screen gone. Enabling it and leaving the app stopped playback. | high | The pause is conditional on that opt-in; the position is still checkpointed on `ON_STOP`/`ON_PAUSE`. |
| L1 | The library asked `PlaybackHistory.resumePoint()` once per video inside `remember{}` on the composition thread: ~2 SHA-256 digests and ~3 preference reads per video (~10,000 digests for 5,000 videos), and the legacy fallback could *write* preferences from there. Four separate `groupBy` passes over the same list. | performance | One `ResumeLookup` snapshot built off the UI thread, `LibraryDerived` computes both derived lists in one pass, and the four groupings collapse into one. |

Measured on the JVM (`LibraryDerivedTest`, 2,000 videos): the old per-video hashing alone is
**90.7 ms** of digests on the calling thread; the snapshot path is **17.1 ms** to build and
**42.0 ms** for all 2,000 lookups, both off the main thread, with no preference reads. Device
timing is BLOCKED (no hardware).

### Performance, second pass

Lint's 28 `AutoboxingStateCreation` infos were all on the player's hot paths - position, duration
and buffered are written every 500 ms, the seek preview and the pinch/pan floats on every pointer
move. They now use `mutableLongStateOf` / `mutableIntStateOf` / `mutableFloatStateOf`, so a write
no longer allocates a box. `lintDebug` is now **0 errors, 0 warnings, 0 issues of any severity**.

### Phase 4 fixtures: the track pickers are verifiable now

`tools/make_track_fixture.py` generates `fixture-tracks.mkv` from ffmpeg's synthetic sources only
(one H.264 video, **two** AAC audio tracks, an embedded SubRip subtitle) and `tools/emulator_qa.sh`
pushes and indexes it. The deck's audio-track and subtitle controls can therefore be driven instead
of recorded N/A, and `player-audio-tracks` is now a verified capture - the first run to exceed the
40-image target.

### Verification actually executed

| Check | Result |
|---|---|
| `testDebugUnitTest` | **333 / 333 PASS** (319 before; +6 `QueueIndexPolicyTest`, +8 `LibraryDerivedTest`) |
| `lintDebug` | **0 errors / 0 warnings / 0 infos** |
| `assembleDebug` + `assembleRelease` + `assembleDebugAndroidTest` | BUILD SUCCESSFUL |
| CI `android-verify` | run **`47403807284`** on `026af90` -> **success** |
| L12 runtime evidence | **43 verified** manifest-backed screenshots, 47 manifest rows, 0 missing, 0 unlisted, 10 unverified, 1 N/A |
| 13-layer audit | rounds **14** and **15 CLEAN**, both on `026af90` -> two consecutive clean rounds |

### Deliverables

| Artifact | SHA-256 |
|---|---|
| `artifacts/4.1/SK-Player-4.1.0-dev-r7-debug.apk` | `b440a76cfbf4e5845154343d16e33bf6252467c241f5c802520bc8ec4c13f507` |
| `artifacts/4.1/SK-Player-4.1.0-dev-r7-release-unsigned.apk` | `17c388589adf121f1244c6b27b7beac22555303267c32fc1005755bd37f6f23c` |

SHA-256 of both verified with `sha256sum -c`. APK identity `com.skplayer.app.debug` 4.1.0-dev
versionCode 28, 16 KB aligned, 4 native libraries, all on the allow-list, libass not packaged.

### Still blocked (unchanged, and honest)

- **Visual inspection**: `look_at_image` answers 403 in this environment; every screenshot is
  published for the owner and none is claimed as visually reviewed.
- **Physical device**: notification controls, lock screen, Bluetooth, screen-off/Doze, PiP,
  lip-sync, equalizer audibility, FGS timing, install-over-3.5.1.
- **`player-subtitle-tracks` / `player-subtitles-on`**: the multi-track fixture exposes both audio
  tracks, but Media3 reported no text track for it on this run, so the subtitle sheet never opened.
  Recorded as unverified with that reason rather than padded.
- **libass** stays experimental and unpackaged; **4.x upload keystore** (BUG18) is still the
  owner's action.

"""

assert "## Session 32" not in src
src = src.replace("# SK PLAYER — WORK PROGRESS\n\n", entry, 1)

# Refresh the summary table rows that state the measured numbers.
src = src.replace(
    "| Runtime evidence (L12) | **38 verified** manifest-backed images, 0 missing, 0 unlisted, 12 unverified, 3 N/A |",
    "| Runtime evidence (L12) | **43 verified** manifest-backed images, 0 missing, 0 unlisted, 10 unverified, 1 N/A |",
)
src = src.replace(
    "- **40+ screenshots: not reached — 38 verified with a green build** (41 was the best single run).",
    "- **40+ screenshots: reached in session 32** — 43 verified with a green build "
    "(`47403807284`); earlier rounds reached 38.",
)

open(PATH, "w").write(src)
print("ok")
