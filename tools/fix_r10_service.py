import io

# ---------------- 1. service claims the exact holder during construction ----------------
p = 'app/src/main/java/com/skplayer/app/service/PlaybackService.kt'
s = io.open(p, encoding='utf-8').read()

old = '''        val built = runCatching { buildSession() }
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

new = '''        val built = runCatching { buildSession() }
        if (built.isFailure) {
            android.util.Log.e(TAG, "playback session could not start", built.exceptionOrNull())
            // R10-01: a failed construction must not leave a claim behind, and it must not take
            // the engine away from another owner. dropOwnership() detaches only this service's
            // key, and the policy decides whether anybody else still needs the engine.
            dropOwnership()
            stopSelf()
        }
    }

    /**
     * Releases this service's ownership claim. Deliberately the **only** place the service
     * touches ownership state: it detaches exactly its own key and never reaches for another
     * engine through `peek()`.
     */
    private fun dropOwnership() {
        val holder = ownedHolder ?: return
        ownedHolder = null
        if (holder.isClosed()) return
        holder.detach(serviceOwnerKey)
        holder.setServiceActive(false)
        // Only this service was using it? Then stop the engine here instead of leaking it.
        if (PlaybackOwnershipPolicy.decide(
                serviceActive = false,
                activitiesAttached = holder.ownerCount(),
                isPlaying = holder.isPlaying(),
            ) != PlaybackOwnershipPolicy.Release.KEEP && !holder.isClosed()
        ) {
            runCatching { holder.backend.exoPlayer.pause() }
            holder.release()
        }
    }'''
assert old in s
s = s.replace(old, new, 1)

old = '''    private fun buildSession() {
        val holder = PlaybackEngineHolder.get(this)'''
new = '''    /**
     * Builds the session over the process engine and claims **that exact instance** (R10-01).
     * The claim happens here, at construction time, so the destroy path never has to guess with
     * `peek()` which engine the service was serving.
     */
    private fun buildSession() {
        val holder = PlaybackEngineHolder.get(this)
        ownedHolder = holder
        holder.attach(serviceOwnerKey)
        holder.setServiceActive(true)'''
assert old in s
s = s.replace(old, new, 1)

# ---------------- 2. destruction: no peek() fallback at all ----------------
old = '''        val holder = ownedHolder ?: PlaybackEngineHolder.peek()
        if (holder != null) {'''
new = '''        // R10-01: no `peek()` fallback. If this service never claimed an engine it must not
        // touch one — reaching for "whatever engine exists right now" could destroy a player
        // that belongs to the activity or to a service instance that is starting up.
        val holder = ownedHolder
        if (holder != null) {'''
assert old in s
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print("service: exact claim at construction, no peek() fallback in destruction")
