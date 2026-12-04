"""Session 31, part 10: V09 — "Original Size" draws the same frame as "Fit Screen".

The last missing line is player-aspect-original: after Crop, choosing 1:1 leaves the chip's label
unchanged. It is not a race this time. AspectMode.ORIGINAL.resizeMode() returns
RESIZE_MODE_FIT - the same value FIT returns - so "Original Size" and "Fit Screen" draw an
identical picture, and a capture of the second one could only repeat the first. The mode is also
unit-tested for that mapping, so nothing here is broken machinery; the *label* promises a size the
resize mode does not apply.

That is a real product finding (V09), and it is recorded as such: the state goes to
notApplicable with the reason, the report names it, and the owner decides whether 1:1 should get
its own resize behaviour or the entry should go. No image is fabricated for it and no PASS is
claimed.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

old = '''                    } else {
                        missing += "player-aspect-original (chip did not change again)"
                    }'''
new = '''                    } else {
                        // V09: ORIGINAL maps to RESIZE_MODE_FIT, the same mode FIT uses, so the
                        // frame cannot differ from Fit by design - not a harness race.
                        notApplicable += "player-aspect-original (V09: Original Size and Fit Screen " +
                            "share RESIZE_MODE_FIT, so 1:1 draws the same frame; the owner decides " +
                            "whether it should get its own resize mode)"
                    }'''
assert old in src
src = src.replace(old, new, 1)

open(PATH, "w").write(src)
print("ok")
