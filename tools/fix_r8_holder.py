import io

p = 'app/src/main/java/com/skplayer/app/playback/PlaybackEngineHolder.kt'
s = io.open(p, encoding='utf-8').read()

s = s.replace('''    /** Activities currently displaying this engine (audit round 7). */
    private val attachedActivities = java.util.concurrent.atomic.AtomicInteger(0)''',
'''    /**
     * Owners currently displaying this engine, keyed by identity (audit R8-01).
     *
     * A plain counter was attached only from `Activity.onStart`, which runs *before* the player
     * screen creates the engine: a holder created later was never attached, so the service could
     * treat it as unowned and pause or release a player the activity was still showing. Keys make
     * attach/detach idempotent and let a caller detach the exact instance it attached.
     */
    private val owners = OwnerRegistry()''', 1)

s = s.replace('''    fun attachActivity() {
        attachedActivities.incrementAndGet()
    }

    fun detachActivity() {
        if (attachedActivities.decrementAndGet() < 0) attachedActivities.set(0)
    }

    fun attachedActivityCount(): Int = attachedActivities.get()''',
'''    /** @return true when this call attached [key]. */
    fun attach(key: Any): Boolean = owners.attach(key)

    /** @return true when [key] really was an owner and is now removed. */
    fun detach(key: Any): Boolean = owners.detach(key)

    fun ownerCount(): Int = owners.size

    fun isOwner(key: Any): Boolean = owners.contains(key)''', 1)

if 'owners.clear()' not in s:
    s = s.replace('    fun release() {', '    fun release() {\n        owners.clear()', 1)

io.open(p, 'w', encoding='utf-8').write(s)
print("holder re-patched minimally")
