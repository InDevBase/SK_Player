package com.skplayer.app.playback

/**
 * Who owns the playback engine right now (audit P3-02).
 *
 * The app must never have two live engines. Exactly one owner exists at a time:
 *
 * - [NONE] — no engine; nothing plays.
 * - [LOCAL] — the player screen owns it (3.5 behaviour); leaving the screen stops.
 * - [BACKGROUND] — the process owns it through the media service; it survives the
 *   screen and the screen-off state.
 *
 * Transitions are explicit and total (see [PlaybackOwnershipPolicy.next]); the
 * Android side ([PlaybackOwnership]) performs the side effects — starting or
 * stopping the service and releasing the previous engine — so an ownership change
 * always tears the old engine down before the new one is used.
 */
enum class EngineOwner { NONE, LOCAL, BACKGROUND }

object PlaybackOwnershipPolicy {

    /**
     * The owner that should be active for a screen that wants to play, given the
     * user's background-audio switch. Reading the switch on every entry is what
     * prevents "local engine + background engine" from coexisting after the user
     * flips the setting.
     */
    fun desiredOwner(backgroundAudioEnabled: Boolean): EngineOwner =
        if (backgroundAudioEnabled) EngineOwner.BACKGROUND else EngineOwner.LOCAL

    /**
     * The concrete transition. `releasePrevious` is true whenever the owner changes,
     * because the old engine must be stopped before the new owner takes over.
     */
    data class Transition(
        val from: EngineOwner,
        val to: EngineOwner,
        val releasePrevious: Boolean,
        val startService: Boolean,
        val stopService: Boolean,
    )

    fun next(from: EngineOwner, to: EngineOwner): Transition = Transition(
        from = from,
        to = to,
        releasePrevious = from != to && from != EngineOwner.NONE,
        // The service is only needed while the process owns the engine.
        startService = to == EngineOwner.BACKGROUND && from != EngineOwner.BACKGROUND,
        stopService = from == EngineOwner.BACKGROUND && to != EngineOwner.BACKGROUND,
    )

    enum class Step { STOP_SERVICE, RELEASE_ENGINE, START_SERVICE }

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

    /** What a dying owner must do with the engine (audit round 7, R7-01). */
    enum class Release { KEEP, PAUSE, RELEASE }

    /**
     * Decides the fate of the engine when an owner goes away.
     *
     * Round 7 fixed a real defect: the old rule looked only at `isPlaying`, so a paused or
     * buffering player was released while an activity still displayed it. Ownership is now
     * explicit - an attached activity always wins, then a live service, and only the last
     * owner may destroy the engine.
     *
     * Round 9: [Release.PAUSE] means "silence it and then destroy it". Pausing without the
     * release left an engine, its equalizer and its audio session alive with no owner, which
     * is a leak, not a safe state.
     */
    fun decide(serviceActive: Boolean, activitiesAttached: Int, isPlaying: Boolean): Release = when {
        activitiesAttached > 0 -> Release.KEEP
        serviceActive -> Release.KEEP
        isPlaying -> Release.PAUSE
        else -> Release.RELEASE
    }

    /** Leaving the player with a local engine stops playback; with the service it does not. */
    fun ownerOnScreenExit(owner: EngineOwner): EngineOwner = when (owner) {
        EngineOwner.LOCAL -> EngineOwner.NONE
        else -> owner
    }
}
