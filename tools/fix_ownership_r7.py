import io

# ---------- 1. explicit ownership policy (pure, unit-testable) ----------
io.open('app/src/main/java/com/skplayer/app/playback/PlaybackOwnershipPolicy.kt', 'w', encoding='utf-8').write('''package com.skplayer.app.playback

/**
 * Audit round 7 (R7-01): the previous rule decided whether to release the engine from the
 * *playing* state alone, so a **paused or buffering** player was released while an activity
 * still displayed it. Ownership is now explicit: an engine may only be destroyed when no
 * activity is attached and the service is gone.
 */
enum class EngineRelease { KEEP, PAUSE, RELEASE }

object PlaybackOwnershipPolicy {

    /**
     * @param serviceActive the MediaSessionService is still alive
     * @param activitiesAttached number of activities currently bound to the engine
     * @param isPlaying audio is actually running right now
     */
    fun decide(serviceActive: Boolean, activitiesAttached: Int, isPlaying: Boolean): EngineRelease = when {
        // Somebody still owns it: never destroy, and never silence another owner's playback.
        activitiesAttached > 0 -> EngineRelease.KEEP
        // The service is alive: it is the owner, nothing to do.
        serviceActive -> EngineRelease.KEEP
        // Neither owner left. Audio must not continue without a notification, but there is
        // nothing to hand the engine to, so pause first and release on the next idle pass.
        isPlaying -> EngineRelease.PAUSE
        else -> EngineRelease.RELEASE
    }
}
''')

# ---------- 2. holder: track attached activities and service state ----------
p = 'app/src/main/java/com/skplayer/app/playback/PlaybackEngineHolder.kt'
s = io.open(p, encoding='utf-8').read()
if 'attachActivity' not in s:
    s = s.replace('''    @Volatile
    private var closed = false''', '''    @Volatile
    private var closed = false

    /** Activities currently displaying this engine (audit round 7). */
    private val attachedActivities = java.util.concurrent.atomic.AtomicInteger(0)''', 1)
    s = s.replace('''    val equalizer = PlatformEqualizer(appContext)''', '''    /** True while a MediaSessionService holds this engine. */
    @Volatile
    var serviceActive: Boolean = false
        private set

    fun attachActivity() {
        attachedActivities.incrementAndGet()
    }

    fun detachActivity() {
        if (attachedActivities.decrementAndGet() < 0) attachedActivities.set(0)
    }

    fun attachedActivityCount(): Int = attachedActivities.get()

    fun setServiceActive(active: Boolean) {
        serviceActive = active
    }

    val equalizer = PlatformEqualizer(appContext)''', 1)
    io.open(p, 'w', encoding='utf-8').write(s)

# ---------- 3. service: mark itself active/inactive, never release a bound engine ----------
p = 'app/src/main/java/com/skplayer/app/service/PlaybackService.kt'
s = io.open(p, encoding='utf-8').read()
old_start = s.index("        val holder = PlaybackEngineHolder.peek()\n        when {")
old_end = s.index("        super.onDestroy()")
s = s[:old_start] + '''        val holder = PlaybackEngineHolder.peek()
        if (holder != null) {
            holder.setServiceActive(false)
            // Audit round 7: ownership is explicit. A paused or buffering player must never be
            // released while an activity is attached; only the last owner releases.
            when (PlaybackOwnershipPolicy.decide(
                serviceActive = false,
                activitiesAttached = holder.attachedActivityCount(),
                isPlaying = holder.isPlaying(),
            )) {
                EngineRelease.KEEP -> Unit
                EngineRelease.PAUSE -> runCatching { holder.backend.exoPlayer.pause() }
                EngineRelease.RELEASE -> holder.release()
            }
        }
''' + s[old_end:]
s = s.replace("import com.skplayer.app.playback.PlaybackEngineHolder",
              "import com.skplayer.app.playback.EngineRelease\nimport com.skplayer.app.playback.PlaybackEngineHolder\nimport com.skplayer.app.playback.PlaybackOwnershipPolicy", 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------- 4. service marks itself active when it starts ----------
if 'setServiceActive(true)' not in s:
    s = io.open(p, encoding='utf-8').read()
    s = s.replace("    override fun onCreate() {", """    override fun onCreate() {
        PlaybackEngineHolder.peek()?.setServiceActive(true)""", 1)
    io.open(p, 'w', encoding='utf-8').write(s)

print("ownership policy added; holder tracks owners; service uses the policy")
