"""Phase 4: the track pickers are verifiable now, because the fixture has tracks.

Earlier rounds recorded `player-subtitle-tracks` and `player-audio-tracks` as N/A: the fixtures
carried no embedded text track and a single audio track, so the deck's Subtitles control launched
the system picker and its Audio track control was disabled by design.

`tools/make_track_fixture.py` now builds `fixture-tracks.mkv` from ffmpeg's synthetic sources: one
H.264 video, **two** AAC audio tracks (440 Hz / 880 Hz) and an embedded SubRip subtitle track. The
harness opens that file and drives both pickers, and also tries to switch subtitles on - the cue
text is the guard, so the state is only counted when the picture really shows it.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

# ---- a general "open this clip" helper, next to the existing reopen path
anchor = '''    /** Reopens the long fixture from the library - the recovery when the player is gone. */'''
helper = '''    /**
     * Opens the file whose name starts with [name] from Movies. Returns true when the deck is up.
     * Used by the track chapter, which needs the multi-track fixture rather than the long one.
     */
    private fun openFixture(name: String, portrait: Boolean = true): Boolean {
        if (!atLibraryRoot()) backToLibraryRoot("open-fixture")
        if (portrait) setRotation(portrait = true)
        if (!tapText("Movies", 1_500)) return false
        val row = await(By.textContains(name), 6_000) ?: return false
        tap(row, 2_500)
        if (!showChrome(4)) return false
        runCatching { device.pressKeyCode(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE) }
        device.waitForIdle(700)
        return deckVisible()
    }

'''
assert anchor in src
src = src.replace(anchor, helper + anchor, 1)

# ---- replace the N/A-only track chapter with real captures
a = src.index("    private fun driveQuickMenu() {")
b = src.index("    /** The deck scrolls horizontally")
new = '''    private fun driveQuickMenu() {
        // The playback menu ("More playback controls") is the transport's overflow slot, and the
        // deck only creates that slot when it cannot fit all five controls. The published trees show
        // PREV/REWIND/PLAY/FORWARD/NEXT at 320x640 AND at 640x320, so on this device menu A does not
        // exist at any width; the rows it held are reached through Playback settings now.
        setRotation(portrait = true)

        // The track pickers need a file that has tracks. fixture-tracks.mkv carries two audio
        // tracks and an embedded SubRip subtitle, so both controls open their own sheet instead of
        // the system picker (tools/make_track_fixture.py).
        if (!openFixture("fixture-tracks")) {
            unverified += "player-audio-tracks (fixture-tracks.mkv did not open this run)"
            unverified += "player-subtitle-tracks (fixture-tracks.mkv did not open this run)"
            return
        }

        if (tapDesc("Audio track", 1_500) && awaitAny(5_000, By.textContains("English"), By.text("Auto")) != null) {
            capture(
                "player-audio-tracks", By.textContains("English"),
                duplicateNote = "the audio track sheet was reached but the frame repeated another " +
                    "capture (a single-track file can look identical)",
            )
            closePlayerSheet()
        } else {
            unverified += "player-audio-tracks (no audio-track sheet; the file exposed one track)"
            closePlayerSheet()
        }

        if (tapDesc("Subtitles", 1_500) && awaitAny(5_000, By.text("Off"), By.textContains("SubRip")) != null) {
            capture("player-subtitle-tracks", By.text("Off"))
            // Turning the embedded track on is its own state, guarded on the cue text itself: the
            // caption only appears on the video when the track really plays.
            if (tapVisibleText("SubRip", settleMs = 1_200) || tapVisibleText("English", settleMs = 1_200)) {
                if (awaitAny(6_000, By.textContains("SK Player QA")) != null) {
                    capture("player-subtitles-on", By.textContains("SK Player QA"))
                } else {
                    unverified += "player-subtitles-on (the track was selected but the cue text was " +
                        "not exposed to the accessibility tree; the picture itself may show it)"
                }
            } else {
                unverified += "player-subtitles-on (no selectable subtitle row in the sheet)"
            }
            closePlayerSheet()
        } else {
            unverified += "player-subtitle-tracks (no subtitle sheet; the file exposed no text track)"
            closePlayerSheet()
        }
        if (!resetToPlayerDeck()) reopenPlayerFromLibrary()
    }

'''
src = src[:a] + new + src[b:]

open(PATH, "w").write(src)
print("ok")
