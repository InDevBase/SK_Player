package com.skplayer.app.playback

/**
 * Identity-based ownership registry (audit R8-01).
 *
 * The engine's owners are activities and player screens. Counting attachments with a bare
 * integer was wrong twice over: `Activity.onStart` runs *before* the player screen creates the
 * engine, and a second attach for the same owner inflated the count so the last-owner cleanup
 * never ran. Keys make attach and detach idempotent and let the caller detach the **exact**
 * instance it attached.
 *
 * Pure Kotlin with no Android dependency so the rule is unit-tested on the JVM.
 */
class OwnerRegistry {

    private val owners: MutableSet<Any> = java.util.Collections.newSetFromMap(
        java.util.concurrent.ConcurrentHashMap<Any, Boolean>(),
    )

    /** @return true when this call attached [key], false when it was already an owner. */
    fun attach(key: Any): Boolean = owners.add(key)

    /** @return true when [key] really was an owner and has now been removed. */
    fun detach(key: Any): Boolean = owners.remove(key)

    fun contains(key: Any): Boolean = owners.contains(key)

    val size: Int get() = owners.size

    fun isEmpty(): Boolean = owners.isEmpty()

    /** Called when the engine is destroyed: a released engine has no owners left. */
    fun clear() = owners.clear()
}
