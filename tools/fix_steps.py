import io

p = 'app/src/main/java/com/skplayer/app/playback/PlaybackOwnership.kt'
s = io.open(p, encoding='utf-8').read()
anchor = "    /** Leaving the player with a local engine stops playback; with the service it does not. */"
add = '''    enum class Step { STOP_SERVICE, RELEASE_ENGINE, START_SERVICE }

    /**
     * The exact order ownership side effects must run in (L05/L06 audit).
     *
     * The service holds a `MediaSession` over the engine's player, so it must be
     * stopped **before** the engine is released; the new owner starts serving
     * afterwards. Returning the order as data keeps the rule testable and stops a
     * future edit from silently reintroducing the release-before-stop bug.
     */
    fun steps(transition: Transition): List<Step> {
        val steps = mutableListOf<Step>()
        if (transition.stopService) steps += Step.STOP_SERVICE
        if (transition.releasePrevious || transition.stopService) steps += Step.RELEASE_ENGINE
        if (transition.startService) steps += Step.START_SERVICE
        return steps
    }

'''
if anchor in s and 'enum class Step' not in s:
    s = s.replace(anchor, add + anchor, 1)
io.open(p, 'w', encoding='utf-8').write(s)

p2 = 'app/src/main/java/com/skplayer/app/playback/MediaItems.kt'
t = io.open(p2, encoding='utf-8').read()
old = """        val transition = PlaybackOwnershipPolicy.next(owner, to)
        // Order matters (L05/L06 audit): the service holds a MediaSession over the
        // engine's player. Releasing the engine first leaves that session with a
        // released player, which Media3 does not support. Stop the service, then
        // release; never the other way round.
        if (transition.stopService) runCatching { stopService(context) }
        if (transition.releasePrevious || transition.stopService) {
            PlaybackEngineHolder.releaseIfCreated()
        }
        if (transition.startService) runCatching { startService(context) }
        owner = to
        return transition"""
new = """        val transition = PlaybackOwnershipPolicy.next(owner, to)
        // The order comes from the tested policy: the service holds a MediaSession over
        // the engine's player, so it must stop before the engine is released.
        PlaybackOwnershipPolicy.steps(transition).forEach { step ->
            when (step) {
                PlaybackOwnershipPolicy.Step.STOP_SERVICE -> runCatching { stopService(context) }
                PlaybackOwnershipPolicy.Step.RELEASE_ENGINE ->
                    PlaybackEngineHolder.releaseIfCreated()
                PlaybackOwnershipPolicy.Step.START_SERVICE -> runCatching { startService(context) }
            }
        }
        owner = to
        return transition"""
if old in t:
    t = t.replace(old, new, 1)
io.open(p2, 'w', encoding='utf-8').write(t)
print('ordering expressed as tested steps')
