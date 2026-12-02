import io

# ---------------- 1. keyed ownership in the holder (audit R8-01) ----------------
p = 'app/src/main/java/com/skplayer/app/playback/PlaybackEngineHolder.kt'
s = io.open(p, encoding='utf-8').read()
old = '''    /** Activities currently displaying this engine (audit round 7). */
    private val attachedActivities = java.util.concurrent.atomic.AtomicInteger(0)'''
new = '''    /**
     * Owners currently displaying this engine, keyed by identity (audit R8-01).
     *
     * The earlier counter was attached only from `Activity.onStart`, which runs *before* the
     * player screen creates the engine: a holder created later was never attached, so the
     * service could decide it was unowned and pause or release a player the activity was
     * still showing. Keys make attach/detach idempotent and independent of timing.
     */
    private val owners: MutableSet<Any> = java.util.Collections.newSetFromMap(
        java.util.concurrent.ConcurrentHashMap<Any, Boolean>(),
    )'''
assert old in s
s = s.replace(old, new, 1)

old = '''    fun attachActivity() {
        attachedActivities.incrementAndGet()
    }

    fun detachActivity() {
        if (attachedActivities.decrementAndGet() < 0) attachedActivities.set(0)
    }

    fun attachedActivityCount(): Int = attachedActivities.get()'''
new = '''    /** Marks [key] as an owner. Returns true when this call was the one that attached it. */
    fun attach(key: Any): Boolean = owners.add(key)

    /** Removes [key] as an owner. Returns true when it really was attached. */
    fun detach(key: Any): Boolean = owners.remove(key)

    fun ownerCount(): Int = owners.size

    /** True when [key] is currently an owner of this engine. */
    fun isOwner(key: Any): Boolean = owners.contains(key)'''
assert old in s
s = s.replace(old, new, 1)

# release() must drop stale owners so a recreated engine starts clean
if 'owners.clear()' not in s:
    idx = s.index('fun release(')
    end = s.index('}', s.index('fun isClosed', idx) if 'fun isClosed' in s[idx:] else idx + 600)
    s = s.replace('''    fun release() {''', '''    fun release() {
        owners.clear()''', 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------------- 2. record the exact holder instance in the activity ----------------
p = 'app/src/main/java/com/skplayer/app/MainActivity.kt'
s = io.open(p, encoding='utf-8').read()
old = '''    override fun onStart() {
        super.onStart()
        // Audit round 7: the activity is an explicit owner of the process engine, so the
        // service can no longer destroy a paused or buffering player that is still on screen.
        PlaybackEngineHolder.peek()?.attachActivity()
    }'''
new = '''    /**
     * Identity used to claim ownership of the process engine (audit R8-01). The activity
     * records the **instance** it attached rather than re-resolving `peek()` later: the
     * engine may be created after `onStart`, or replaced while the activity lives, and a
     * detach must never hit a holder it never attached to.
     */
    private val engineOwnerKey = Any()

    /** Claims ownership of [holder] and records it; idempotent and instance-exact. */
    private fun claimEngine(holder: PlaybackEngineHolder?) {
        if (holder == null) return
        holder.attach(engineOwnerKey)
        attachedHolder = holder
    }

    private fun releaseEngineClaim() {
        val holder = attachedHolder ?: return
        attachedHolder = null
        if (!holder.isClosed()) holder.detach(engineOwnerKey)
    }

    override fun onStart() {
        super.onStart()
        // Audit round 7/8: the activity is an explicit owner of the process engine, so the
        // service can no longer destroy a paused or buffering player that is still on screen.
        claimEngine(PlaybackEngineHolder.peek())
    }'''
assert old in s
s = s.replace(old, new, 1)

old = '''        // Release only if this was the last owner. Deliberately no pause here: leaving the
        // screen must keep the historical playback behaviour.
        val holder = PlaybackEngineHolder.peek()
        if (holder != null) {
            holder.detachActivity()
            val decision = PlaybackOwnershipPolicy.decide(
                serviceActive = holder.serviceActive,
                activitiesAttached = holder.attachedActivityCount(),
                isPlaying = holder.isPlaying(),
            )
            if (decision == PlaybackOwnershipPolicy.Release.RELEASE) holder.release()
        }'''
new = '''        // Release only if this was the last owner. Deliberately no pause here: leaving the
        // screen must keep the historical playback behaviour. The detach is resolved through
        // the recorded instance, so an engine created after onStart is handled too.
        val holder = attachedHolder
        releaseEngineClaim()
        if (holder != null && !holder.isClosed()) {
            val decision = PlaybackOwnershipPolicy.decide(
                serviceActive = holder.serviceActive,
                activitiesAttached = holder.ownerCount(),
                isPlaying = holder.isPlaying(),
            )
            if (decision == PlaybackOwnershipPolicy.Release.RELEASE) holder.release()
        }'''
assert old in s
s = s.replace(old, new, 1)

# field declaration
if 'private var attachedHolder' not in s:
    s = s.replace('''    private val engineOwnerKey = Any()''', '''    private val engineOwnerKey = Any()

    /** The exact engine instance this activity attached, or null when it owns nothing. */
    private var attachedHolder: PlaybackEngineHolder? = null''', 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------------- 3. the player screen claims ownership as soon as it gets the engine ----------------
p = 'app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt'
s = io.open(p, encoding='utf-8').read()
old = '''        if (useBackgroundEngine) PlaybackEngineHolder.get(context) else null'''
new = '''        if (useBackgroundEngine) PlaybackEngineHolder.get(context) else null'''
assert old in s

# add a DisposableEffect right after the engine is resolved
marker = '''        if (useBackgroundEngine) PlaybackEngineHolder.get(context) else null'''
idx = s.index(marker) + len(marker)
tail = s[idx:]
# find the end of that statement block (next closing brace of the remember block)
insert = '''
    // Audit R8-01: the engine may be created here, after Activity.onStart already ran, so the
    // screen claims ownership itself. The key is stable for the lifetime of the screen and the
    // claim is dropped when the screen leaves, which is exactly when it stops owning the player.
    val screenOwnerKey = remember { Any() }
    DisposableEffect(sharedEngine) {
        sharedEngine?.attach(screenOwnerKey)
        onDispose { sharedEngine?.detach(screenOwnerKey) }
    }
'''
s = s[:idx] + tail[:tail.index('\n')] + insert + tail[tail.index('\n'):]
io.open(p, 'w', encoding='utf-8').write(s)
print("keyed ownership wired: holder, activity instance tracking, player screen claim")
