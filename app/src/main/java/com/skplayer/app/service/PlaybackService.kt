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
        holder.detachService(serviceOwnerKey)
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
    }

    /**
     * Builds the session over the process engine and claims **that exact instance** (R10-01).
     * The claim happens here, at construction time, so the destroy path never has to guess with
     * `peek()` which engine the service was serving.
     */
    private fun buildSession() {
        val holder = PlaybackEngineHolder.get(this)
        ownedHolder = holder
        holder.attach(serviceOwnerKey)
        holder.attachService(serviceOwnerKey)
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
        // R10-01: no `peek()` fallback — the service acts only on the instance it claimed while
        // constructing the session, so a dying service can never destroy a player that belongs
        // to the activity or to a service instance that is starting up.
        //
        // R11-01: this used to repeat the detach-and-decide sequence that dropOwnership()
        // already implements. Two copies of an ownership teardown is exactly how the earlier
        // bugs reappear, so destruction now delegates to the single helper.
        dropOwnership()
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
