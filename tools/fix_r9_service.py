import io

p = 'app/src/main/java/com/skplayer/app/service/PlaybackService.kt'
s = io.open(p, encoding='utf-8').read()

# ---- R9-01 / R9-03: the service must own, and flag, the exact holder instance it serves ----
old = '''    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        PlaybackEngineHolder.peek()?.setServiceActive(true)
        super.onCreate()'''
new = '''    private var mediaSession: MediaSession? = null

    /**
     * Ownership identity of this service (audit R9-01/R9-03).
     *
     * The service used to flag and later release whatever `peek()` returned. In the normal
     * start order the engine does not exist yet at `onCreate`, so the "service is active" flag
     * was never set on the holder that was created a moment later — after which the policy saw
     * an unowned engine and could pause or release a player the service was actively serving.
     * The service now records the exact instance it claimed, like the activity does.
     */
    private val serviceOwnerKey = Any()

    /** The exact engine instance this service claimed, or null when it owns nothing. */
    private var ownedHolder: PlaybackEngineHolder? = null

    override fun onCreate() {
        super.onCreate()'''
assert old in s
s = s.replace(old, new, 1)

# claim the exact instance right after the session is built, and clear it if the build failed
old = '''        val built = runCatching { buildSession() }
        if (built.isFailure) {
            android.util.Log.e(TAG, "playback session could not start", built.exceptionOrNull())
            stopSelf()
        }
    }'''
new = '''        val built = runCatching { buildSession() }
        if (built.isFailure) {
            android.util.Log.e(TAG, "playback session could not start", built.exceptionOrNull())
            // R9-05: a failed start must not leave the engine flagged as service-owned.
            dropOwnership()
            stopSelf()
        } else {
            // buildSession() has just created (or found) the engine; claim that instance.
            PlaybackEngineHolder.peek()?.let { holder ->
                ownedHolder = holder
                holder.attach(serviceOwnerKey)
                holder.setServiceActive(true)
            }
        }
    }

    /** Releases this service's ownership of the engine without touching other owners. */
    private fun dropOwnership() {
        val holder = ownedHolder ?: return
        ownedHolder = null
        if (!holder.isClosed()) {
            holder.detach(serviceOwnerKey)
            holder.setServiceActive(false)
        }
    }'''
assert old in s
s = s.replace(old, new, 1)

# ---- R9-02 / R9-04: last-owner cleanup must actually finish, including after a pause ----
old = '''        val holder = PlaybackEngineHolder.peek()
        if (holder != null) {
            holder.setServiceActive(false)
            // Audit round 7: ownership is explicit. A paused or buffering player must never be
            // released while an activity is attached; only the last owner releases.
            when (PlaybackOwnershipPolicy.decide(
                serviceActive = false,
                activitiesAttached = holder.ownerCount(),
                isPlaying = holder.isPlaying(),
            )) {
                PlaybackOwnershipPolicy.Release.KEEP -> Unit
                PlaybackOwnershipPolicy.Release.PAUSE -> runCatching { holder.backend.exoPlayer.pause() }
                PlaybackOwnershipPolicy.Release.RELEASE -> holder.release()
            }
        }'''
new = '''        val holder = ownedHolder ?: PlaybackEngineHolder.peek()
        if (holder != null) {
            // Drop this service's claim first, so the decision below counts the owners that
            // remain rather than this dying service.
            ownedHolder = null
            if (!holder.isClosed()) {
                holder.detach(serviceOwnerKey)
                holder.setServiceActive(false)
            }
            when (PlaybackOwnershipPolicy.decide(
                serviceActive = holder.isOwner(serviceOwnerKey),
                activitiesAttached = holder.ownerCount(),
                isPlaying = holder.isPlaying(),
            )) {
                PlaybackOwnershipPolicy.Release.KEEP -> Unit
                // R9-02: pausing alone left an engine, an equalizer and its audio session alive
                // with nobody owning them. Pause first (never leave orphan sound), then release.
                PlaybackOwnershipPolicy.Release.PAUSE -> {
                    runCatching { holder.backend.exoPlayer.pause() }
                    if (!holder.isClosed()) holder.release()
                }
                PlaybackOwnershipPolicy.Release.RELEASE -> if (!holder.isClosed()) holder.release()
            }
        }'''
assert old in s
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---- R9-02: document the PAUSE semantics on the policy so the contract is explicit ----
p = 'app/src/main/java/com/skplayer/app/playback/PlaybackOwnership.kt'
s = io.open(p, encoding='utf-8').read()
old = '''     * Round 7 fixed a real defect: the old rule looked only at `isPlaying`, so a paused or
     * buffering player was released while an activity still displayed it. Ownership is now
     * explicit - an attached activity always wins, then a live service, and only the last
     * owner may destroy the engine.'''
new = '''     * Round 7 fixed a real defect: the old rule looked only at `isPlaying`, so a paused or
     * buffering player was released while an activity still displayed it. Ownership is now
     * explicit - an attached activity always wins, then a live service, and only the last
     * owner may destroy the engine.
     *
     * Round 9: [Release.PAUSE] means "silence it and then destroy it". Pausing without the
     * release left an engine, its equalizer and its audio session alive with no owner, which
     * is a leak, not a safe state.'''
assert old in s
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print("service claims the exact holder instance; last-owner pause now releases")
