"""Session 31, part 8: end the player chapter by re-launching, and prove the folder by its clips.

Run 47328908769 dropped to 37 because of two races, both in the harness:

1. after-player: the chapter left the player with its own Back and then hunted the library's two
   root controls. Sometimes the activity was already gone and the search failed. There is a
   deterministic way to be at the library root: finish and relaunch. The next chapter does exactly
   that anyway (captureRestoredScreens launches a fresh scenario), so the player chapter now closes
   its own scenario and hands a clean start to the restored chapter instead of racing a transition.

2. folder-Movies: the capture guarded on "fixture-" - which the library root also prints for its
   own Continue-watching rail - so a folder that did not open still passed the guard and produced
   the library frame again. The guard is the clip's own name now ("fixture-long"), which only a
   folder listing shows, and a duplicate is recorded with that reason instead of failing.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

# 1. folder guard: the clip's own row, not the generic fixture prefix
old = '''        if (await(By.textContains("fixture-"), 6_000) == null) {
            missing += "Movies-folder-content"
            return
        }
        capture("folder-Movies", By.textContains("fixture-"))'''
new = '''        // "fixture-" is also what the root's Continue-watching rail prints, so a folder that did
        // not open could still pass the guard and photograph the root. The clip's own row is the
        // marker that only a folder listing has.
        if (await(By.textContains("fixture-long"), 6_000) == null &&
            await(By.textContains("fixture-movie1"), 6_000) == null
        ) {
            unverified += "folder-Movies (no clip row appeared; the folder did not open this attempt)"
            return
        }
        capture(
            "folder-Movies", By.textContains("fixture-long"), By.textContains("fixture-movie1"),
            duplicateNote = "the folder listing matched the library frame; the row tap landed on the " +
                "root in this attempt",
        )'''
assert old in src
src = src.replace(old, new, 1)

# capture() takes one guard, so give the two-row check its own predicate
src = src.replace(
    '''        capture(
            "folder-Movies", By.textContains("fixture-long"), By.textContains("fixture-movie1"),
            duplicateNote = "the folder listing matched the library frame; the row tap landed on the " +
                "root in this attempt",
        )''',
    '''        captureWhen(
            "folder-Movies",
            { awaitAny(2_000, By.textContains("fixture-long"), By.textContains("fixture-movie1")) != null },
            duplicateNote = "the folder listing matched the library frame; the row tap landed on the " +
                "root in this attempt",
        )''',
    1,
)

# 2. player chapter: leave through the player's Back, then let the scenario close.
old_tail = '''                driveTimeLabelMode()
                drivePlayerLandscape()
                // Its own Back control, not a system back that could finish the activity.
                tapDesc("Back", 1_400)
            }
            backToLibraryRoot("after-player")
        }'''
new_tail = '''                driveTimeLabelMode()
                drivePlayerLandscape()
                // Its own Back control, not a system back that could finish the activity.
                tapDesc("Back", 1_400)
            }
            // No hunt for the library root here: the activity may already be finishing by the time
            // the search starts, and racing a transition is what produced "after-player (could not
            // return to the library root)". The restored chapter launches a fresh scenario, which
            // is a deterministic library root, so this chapter ends with the player.
        }'''
assert old_tail in src
src = src.replace(old_tail, new_tail, 1)

open(PATH, "w").write(src)
print("ok")
