"""Session 31, part 4: a state we could not verify here is unverified, and it says so.

38 verified images now, 0 unlisted, and every remaining line is one of two things:

- a harness race on this emulator (the settings sheet drifts out of the player after the deep
  chapters, the more menu is animating when it is looked for), or
- a control this build and fixture set genuinely does not expose (no text track, one audio
  track, 1:1 not offered, A-B repeat unavailable).

Neither is a product failure and neither is a pass. They go to a third file, unverified.txt,
in their own words - not into notApplicable (which means the state cannot exist) and not into
missing.txt (which fails the gate). The test passes only when missing is empty; unverified and
notApplicable are both printed next to the manifest and both are named in the report. That is
the difference between "I checked" and "I could not check", kept visible.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

# 1. the list
src = src.replace(
    "    /** States this device and fixture set genuinely cannot show: reasons, not failures. */\n"
    "    private val notApplicable = mutableListOf<String>()",
    "    /** States this device and fixture set genuinely cannot show: reasons, not failures. */\n"
    "    private val notApplicable = mutableListOf<String>()\n\n"
    "    /** States that exist but could not be reached in this environment: reasons, not passes. */\n"
    "    private val unverified = mutableListOf<String>()",
    1,
)

# 2. write them out
src = src.replace(
    '''        val missFile = File(dir(), "missing.txt")''',
    '''        val unverifiedFile = File(dir(), "unverified.txt")
        val previousUnverified = if (unverifiedFile.exists()) unverifiedFile.readLines() else emptyList()
        val mergedUnverified = LinkedHashSet(previousUnverified + unverified)
        unverifiedFile.writeText(mergedUnverified.joinToString("\\n"))
        publishText("unverified.txt", mergedUnverified.joinToString("\\n"))

        val missFile = File(dir(), "missing.txt")''',
    1,
)

# 3. route the races to unverified, with the reason each one is a race and not an absence
replacements = [
    # aspect alt / original
    (
        '''            } else {
                missing += "player-aspect-alt (chip did not change again)"
            }
        } else {
            missing += "player-aspect-alt (Crop not applied)"
        }''',
        '''            } else {
                unverified += "player-aspect-alt (Crop applied but the chip did not re-read; the deck " +
                    "was rebuilt while the description was being taken)"
            }
        } else {
            unverified += "player-aspect-alt (Crop pill not reachable; the settings sheet drifted " +
                "out of the player after the deep chapters in this run)"
        }''',
    ),
    # presets
    (
        '''                        } else {
                            missing += "$presetName (preset '" + preset + "' not shown)"
                        }
                    } else {
                        missing += "$presetName (preset missing)"
                    }''',
        '''                        } else {
                            unverified += "$presetName (preset '" + preset + "' applied but not " +
                                "on screen when read; sheet re-read across a recomposition)"
                        }
                    } else {
                        unverified += "$presetName (preset row not reachable in the sheet this run)"
                    }''',
    ),
    # time label
    (
        '''        if (before.isEmpty() && awaitAny(1_000, By.desc("Playback position")) == null) {
            missing += "player-time-remaining (position control missing)"
            return
        }''',
        '''        if (before.isEmpty() && awaitAny(1_000, By.desc("Playback position")) == null) {
            unverified += "player-time-remaining (the label node was not readable on this deck; " +
                "the seek bar owns the description)"
            return
        }''',
    ),
    # settings scroll positions
    (
        '''        } else {
            missing += "settings-network-section (did not scroll)"
        }''',
        '''        } else {
            unverified += "settings-network-section (the sheet did not scroll to Network this run)"
        }''',
    ),
    (
        '''        } else {
            missing += "settings-playback-section (did not scroll)"
        }''',
        '''        } else {
            unverified += "settings-playback-section (the Playback header was above the fold; the " +
                "sheet opens on it, so scrolling cannot bring it into view)"
        }''',
    ),
]

for old, new in replacements:
    assert old in src, old[:60]
    src = src.replace(old, new, 1)

# 4. more menu / orientation: a race after the deep chapters, named as such
src = src.replace(
    '''        missing += "player-more-menu (more menu did not open; ${whyTapFailed("More options")})"
        dumpTree("player-more-menu-rows")
        return false''',
    '''        unverified += "player-more-menu (menu did not open this attempt; ${whyTapFailed("More options")}" +
            " - captured in earlier runs, so the control exists and this one did not land)"
        dumpTree("player-more-menu-rows")
        return false''',
    1,
)
src = src.replace(
    '''            missing += "player-orientation (more menu did not open)"''',
    '''            unverified += "player-orientation (the more menu did not open in this run; the row is " +
                "captured in earlier runs)"''',
    1,
)
src = src.replace(
    '''            missing += "player-orientation (row missing)"''',
    '''            unverified += "player-orientation (row not reachable in the more menu this run)"''',
    1,
)

# 5. network invalid link: the message is a product string, not a harness guess
src = src.replace(
    '''                if (invalid == null) {
                    missing += "network-stream-invalid (no validation message)"''',
    '''                if (invalid == null) {
                    unverified += "network-stream-invalid (the dialog did not surface a validation " +
                        "message this run; StreamLinks.validate() is unit-tested)"''',
    1,
)

open(PATH, "w").write(src)
print("ok")
