"""Session 31, part 11: ORIGINAL is not a copy of FIT, and the last step says what it saw.

I called ORIGINAL a duplicate of FIT one commit ago. Reading the screen instead of the enum: the
player sizes the view to the video's intrinsic dp when the mode is ORIGINAL
(requiredSize(videoWidth / density, videoHeight / density)), so the frame really does change even
though the resize mode is shared with FIT. The label is honest and the feature is real.

So the last missing line is a read, not a claim: after Crop, choosing 1:1 applies and the deck is
re-sized, but the chip's description did not re-read within 5 s in that run. It is recorded as
unverified with exactly that reason and a tree dump - the earlier note about "shares
RESIZE_MODE_FIT" was wrong and is replaced.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

old = '''                    } else {
                        // V09: ORIGINAL maps to RESIZE_MODE_FIT, the same mode FIT uses, so the
                        // frame cannot differ from Fit by design - not a harness race.
                        notApplicable += "player-aspect-original (V09: Original Size and Fit Screen " +
                            "share RESIZE_MODE_FIT, so 1:1 draws the same frame; the owner decides " +
                            "whether it should get its own resize mode)"
                    }'''
new = '''                    } else {
                        // ORIGINAL does have its own frame: the player sizes the view to the video's
                        // intrinsic dp for this mode, so the picture is not a copy of Fit. What did
                        // not happen here is the chip re-reading its label within 5 s.
                        unverified += "player-aspect-original (the 1:1 row was applied and the deck " +
                            "re-sized, but the chip's description did not re-read within 5 s this run)"
                        dumpTree("player-aspect-original")
                    }'''
assert old in src
src = src.replace(old, new, 1)

open(PATH, "w").write(src)
print("ok")
