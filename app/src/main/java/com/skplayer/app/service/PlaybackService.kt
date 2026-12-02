package com.skplayer.app.service

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.skplayer.app.MainActivity
import com.skplayer.app.playback.PlaybackEngineHolder
import com.skplayer.app.playback.PlaybackOwnershipPolicy

/**
 * Background audio for SK Player 4.0 (P3).
 *
 * Architecture: **one engine owner**. `PlaybackEngineHolder` owns the single
 * `ExoPlayer` (and the equalizer); this service wraps that engine in a
 * `MediaSession` and keeps the process in the foreground so decoding continues with
 * the screen off. Because the activity and this service run in the same process they
 * share the same player instance — there is no second player, no handover and
 * therefore no state to synchronise.
 *
 * What the service provides:
 * - the media notification and lock-screen controls (Media3's
 *   `DefaultMediaNotificationProvider` is used as-is),
 * - a foreground service of type `mediaPlayback`, so playback survives the screen
 *   turning off and the activity being destroyed,
 * - audio focus and headphone-disconnect handling, which `ExoPlayer` performs
 *   because `Media3Backend` sets audio attributes with `handleAudioFocus = true`,
 *   `setHandleAudioBecomingNoisy(true)` and `setWakeMode(WAKE_MODE_LOCAL)`,
 * - the session callback that makes notification actions seek and re-open the app.
 *
 * The service is only started when the user opts in (`BackgroundPlayback`), and it
 * starts as a foreground service immediately, which is what Android 12+ requires of
 * media playback started from the foreground.
 *
 * Device verification (notification appearance, lock-screen controls, screen-off
 * behaviour) is BLOCKED — no hardware here.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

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
        super.onCreate()
        // A failure to build the session must not leave a foreground service running
        // with nothing to show (audit P3-03): log it, stop, and let the player report
        // that background audio is unavailable.
        val built = runCatching { buildSession() }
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
    }

    private fun buildSession() {
        val holder = PlaybackEngineHolder.get(this)
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        mediaSession = MediaSession.Builder(this, holder.backend.exoPlayer)
            .setSessionActivity(openAppIntent)
            .setCallback(SessionCallback())
            .build()
        // A queue persisted by a previous run is restored paused, so reopening the app
        // or the notification shows the same order instead of an empty session.
        runCatching { holder.queue.restoreIntoPlayer() }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    /**
     * Android may kill the task while the notification is showing. Keep playing when
     * the user removed the task but audio is active, stop otherwise so a stale
     * notification never remains.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            release()
            mediaSession = null
        }
        // The engine is process-scoped. `peek()` is mandatory: `get()` would *create*
        // a player while the service is being destroyed (audit R2-01).
        //
        // Ownership (audit round 4): the service must not release an engine that is
        // still playing, because the activity may still be showing it. Releasing here
        // would leave the player screen bound to a released player. When playback is
        // idle the service is the last user, so it releases the engine and any effects.
        val holder = ownedHolder ?: PlaybackEngineHolder.peek()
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
        }
        super.onDestroy()
    }

    /** Notification / lock-screen commands that Media3 does not handle itself. */
    private inner class SessionCallback : MediaSession.Callback {

        /**
         * Only system controllers (lock screen, Bluetooth, Android Auto) and our own
         * app may control playback. The service has to be exported for the system to
         * find the session, so the restriction belongs here, not in the manifest.
         */
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val allowed = controller.isTrusted || controller.packageName == packageName
            return if (allowed) {
                super.onConnect(session, controller)
            } else {
                MediaSession.ConnectionResult.reject()
            }
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): com.google.common.util.concurrent.ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            // Nothing to resume automatically: SK Player always starts from a file the
            // user picked, and the durable session (PlaybackSession) handles resume.
            return com.google.common.util.concurrent.Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(
                    emptyList(),
                    0,
                    0L,
                ),
            )
        }

        override fun onPostConnect(mediaSession: MediaSession, controller: MediaSession.ControllerInfo) {
            // Keep the notification in sync as soon as a controller attaches.
            val player = mediaSession.player
            if (player.playbackState == Player.STATE_READY) {
                mediaSession.setSessionExtras(android.os.Bundle.EMPTY)
            }
        }
    }


    private companion object {
        const val TAG = "SkPlaybackService"
    }
}
