import io, os

# merge the round-7 release decision into the existing ownership policy object
p = 'app/src/main/java/com/skplayer/app/playback/PlaybackOwnership.kt'
s = io.open(p, encoding='utf-8').read()
if 'enum class Release' not in s:
    s = s.replace('''    /** Leaving the player with a local engine stops playback; with the service it does not. */''',
'''    /** What a dying owner must do with the engine (audit round 7, R7-01). */
    enum class Release { KEEP, PAUSE, RELEASE }

    /**
     * Decides the fate of the engine when an owner goes away.
     *
     * Round 7 fixed a real defect: the old rule looked only at `isPlaying`, so a paused or
     * buffering player was released while an activity still displayed it. Ownership is now
     * explicit - an attached activity always wins, then a live service, and only the last
     * owner may destroy the engine.
     */
    fun decide(serviceActive: Boolean, activitiesAttached: Int, isPlaying: Boolean): Release = when {
        activitiesAttached > 0 -> Release.KEEP
        serviceActive -> Release.KEEP
        isPlaying -> Release.PAUSE
        else -> Release.RELEASE
    }

    /** Leaving the player with a local engine stops playback; with the service it does not. */''', 1)
    io.open(p, 'w', encoding='utf-8').write(s)

# remove the throwaway policy file if it survived
tmp = 'app/src/main/java/com/skplayer/app/playback/PlaybackOwnershipPolicy.kt'
if os.path.exists(tmp):
    os.remove(tmp)

# service
p = 'app/src/main/java/com/skplayer/app/service/PlaybackService.kt'
s = io.open(p, encoding='utf-8').read()
s = s.replace("import com.skplayer.app.playback.EngineRelease\n", "")
s = s.replace("EngineRelease.KEEP", "PlaybackOwnershipPolicy.Release.KEEP")
s = s.replace("EngineRelease.PAUSE", "PlaybackOwnershipPolicy.Release.PAUSE")
s = s.replace("EngineRelease.RELEASE", "PlaybackOwnershipPolicy.Release.RELEASE")
io.open(p, 'w', encoding='utf-8').write(s)

# activity
p = 'app/src/main/java/com/skplayer/app/MainActivity.kt'
s = io.open(p, encoding='utf-8').read()
s = s.replace("import com.skplayer.app.playback.EngineRelease\n", "")
s = s.replace("if (decision == EngineRelease.RELEASE)",
              "if (decision == PlaybackOwnershipPolicy.Release.RELEASE)")
io.open(p, 'w', encoding='utf-8').write(s)

print("merged into the existing ownership policy object")
