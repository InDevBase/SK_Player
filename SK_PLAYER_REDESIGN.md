# SK Player 3.4 — Playback UX & PiP Correction

## Scope

Focused fix of the existing landscape player. Home screen, network stream screen,
Media3/ExoPlayer engine and the local library were not redesigned.

Version **3.4** (`versionCode 24`), package `com.skplayer.app`.

## Root causes found in the audit

1. **Preparation/buffering state was conflated**
   - The status chip was driven by `prepared` plus a 400 ms hint timer, and did not
     take `isPlaying` into account. A state transition that missed or reset READY
     could leave the chip visible.
   - Both Play/Pause buttons replaced the icon with a spinner whenever `buffering`
     was true, so a buffering video looked like it was still preparing.
   - Local and network buffering shared the same `buffering` flag.

2. **PiP was manual-only**
   - There was no `onUserLeaveHint`, no `setAutoEnterEnabled`, and no Activity-level
     playback state, so pressing Home simply backgrounded the app.

3. **Aspect control was a menu**
   - Tapping opened a dropdown instead of cycling modes; Fill was conditionally
     disabled. That is why a tap did not change the mode once per tap.

4. **Bottom controls were undersized**
   - Fixed 40dp buttons and 52dp play button, 20dp icons, and no max width meant weak
     controls on phones and oversized gaps on wide screens.

5. **Auto-hide did not track control interaction**
   - A 3 s timer could hide controls immediately after a button press.

## Fixes applied

### 1. Preparation / buffering

- Added `playbackStarted = prepared || isPlaying`; `onIsPlayingChanged(true)` also
  marks the player ready, so the chip cannot remain over a playing video.
- The status text is now produced by one pure function (`PlaybackPolicy.kt`):
  - local not started → `Preparing video…` (only after the 400 ms slow-start hint)
  - network not started → `Connecting…`
  - network started + buffering → `Buffering…`
  - ready / playing → nothing
  - error → no chip (error panel instead)
- Removed the spinner from both Play/Pause buttons. They always show real
  Play/Pause icons; buffering is shown only by the status chip.
- Local playback can never show “Connecting/Buffering”.
- No full-screen preparation overlay exists; only the small chip.

### 2. Automatic PiP

- Activity-level `playbackActive` is updated from the player while genuinely playing.
- Android 12+ uses `setAutoEnterEnabled(true)` plus `setSourceRectHint`.
- Android 8–11 uses `onUserLeaveHint()` to enter PiP with the video aspect ratio.
- `onPictureInPictureModeChanged` is handled, and the player receives a `pipActive`
  state instead of polling every 500 ms.
- Auto-enter is disabled when paused, on error, when already in PiP, and on dispose.
- Manual PiP remains a bottom-bar button.
- Playback continues in PiP; on return the landscape player is restored and controls
  reappear. Back navigation is unchanged.

### 3. Aspect cycling

- One tap = one mode step:
  `Fit → Crop → Fill → Original → Fit`.
- Default is Fit; no dropdown, no selection dialog, no automatic fallback.
- Current mode is always written on the button and a small “Aspect · …” chip appears
  for 1.3 s after each tap.
- Fit/Crop/Original never stretch. Only the explicitly selected Fill mode stretches,
  and the confirmation chip says `Fill (stretch)`.
- Selection is persisted in `sk_player_settings`.

### 4. Bottom controls

- Order: `Lock → Previous → Rewind 10 → Play/Pause → Forward 10 → Next → PiP → Aspect`.
- Buttons are 48dp (44dp / 40dp / 36dp on narrower windows), centre Play is 64dp,
  the floating centre control is still 86dp (72dp on short screens).
- Icons: 24dp standard, 22dp for the 10-second glyphs, 22dp + label for aspect.
- Higher-contrast glass fills and borders; disabled Previous/Next dim the whole button.
- The transport row is capped at 760dp and centred, so tablets do not get huge gaps.
- Side padding is responsive (20 / 12 / 8 / 6dp); safe-drawing insets keep controls
  clear of cutouts and gesture navigation.
- The floating centre button lifts on short screens so it never overlaps the timeline.

### 5. Control visibility

- Tap the video → controls show.
- Auto-hide after **2.8 s** of active playback.
- Hidden only while playing; paused, dragging, long-press 2×, dialogs, settings,
  More menu and PiP all block hiding.
- Button presses and aspect changes restart the timer (`interactionTick`).

## Changed files

```
app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt
app/src/main/java/com/skplayer/app/MainActivity.kt
app/src/main/java/com/skplayer/app/ui/AspectMode.kt
app/src/main/java/com/skplayer/app/ui/PlaybackPolicy.kt        (new)
app/src/test/java/com/skplayer/app/AspectModeTest.kt            (new)
app/src/test/java/com/skplayer/app/PlaybackPolicyTest.kt        (new)
app/src/main/java/com/skplayer/app/ui/LibraryScreen.kt          (version label)
app/build.gradle.kts                                            (3.4 / 24)
tools/make_previews.py, previews/player.png                     (new control sizes)
SK_PLAYER_REDESIGN.md
```

`AspectMath.kt` and its test were removed because Fill is now an explicit stretch
mode rather than a conditionally available mode.

## Test results

| Check | Result |
|---|---|
| `gradle assembleDebug` | ✅ BUILD SUCCESSFUL |
| `gradle testDebugUnitTest` | ✅ **21 tests, 0 failures** |
| `gradle lintDebug` | ✅ **0 errors** (15 advisory warnings) |
| Manifest | PiP supported; configChanges retained; portrait library / landscape player |

Unit tests:

- `PlaybackPolicyTest` (8): ready/playing hides every status, local never shows
  network text, network connecting/buffering, error hides status, auto-PiP only while
  playing+prepared and not errored/in PiP.
- `AspectModeTest` (3): exact cycle order, four taps wrap to Fit, one step per tap.
- `StreamLinksTest` (10): unchanged network URL validation regression tests.

**Not tested on a device.** This container has no emulator, no `/dev/kvm`, and no
connected Android device, so Home→PiP, decoder start and touch behaviour could not be
runtime-observed. The implementation and its state policies are tested at the unit
level; the checklist below is required on a phone.

## Device test checklist

1. Open a local MP4 → `Preparing video…` (if shown at all) disappears on first frame;
   no spinner remains over playback.
2. Play → press Home → auto PiP (Android 8–11 via `onUserLeaveHint`, 12+ via
   auto-enter); playback continues.
3. Return from PiP → landscape player restored, controls visible.
4. Pause → press Home → no PiP; app backgrounds in the paused state.
5. Tap Aspect repeatedly → exactly Fit → Crop → Fill → Original → Fit.
6. Fit/Crop/Original never stretch; Fill shows `Fill (stretch)`.
7. Lock, Prev, Rewind, Play, Forward, Next, PiP, Aspect each perform their action.
8. Short/long video, portrait/landscape source.
9. Resume position, subtitles, audio tracks, gestures, back navigation.

## APK

```
/root/skplayer/SK-Player-3.4-debug.apk
```

```bash
adb install -r /root/skplayer/SK-Player-3.4-debug.apk
```

Preview: `previews/player.png` (design render, not a device capture).
