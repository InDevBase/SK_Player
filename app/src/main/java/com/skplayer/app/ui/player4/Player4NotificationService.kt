@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat

/**
 * The media notification for background audio in the 4.2 player.
 *
 * Why this exists instead of Media3's own notification: the shipped `PlaybackService` is a
 * `MediaSessionService`, and starting it as a foreground service from the player screen tripped
 * Android's `startForeground` deadline (the process was killed before the session posted its
 * notification). This service takes the foreground immediately in `onStartCommand`, with a
 * notification it builds itself, and drives the same process-owned engine through
 * [com.skplayer.app.playback.PlaybackEngineHolder].
 */
class Player4NotificationService : Service() {

    private var attachedHolder: com.skplayer.app.playback.PlaybackEngineHolder? = null

    /**
     * G13-05: the notification follows the engine, not only the buttons. This listener refreshes it
     * when playback starts, pauses, or moves to the next item by itself.
     */
    private val engineListener = object : androidx.media3.common.Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = refresh()

        override fun onMediaItemTransition(
            mediaItem: androidx.media3.common.MediaItem?,
            reason: Int,
        ) = refresh()
    }

    private fun ensureListenerAttached(live: com.skplayer.app.playback.PlaybackEngineHolder) {
        if (attachedHolder === live) return
        attachedHolder?.let { prev ->
            runCatching { prev.backend.exoPlayer.removeListener(engineListener) }
        }
        attachedHolder = live
        runCatching { live.backend.exoPlayer.addListener(engineListener) }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        // Never call PlaybackEngineHolder.get() in onCreate(): a service restart with no live
        // engine must stop cleanly in onStartCommand() without creating an ownerless ExoPlayer.
        com.skplayer.app.playback.PlaybackEngineHolder.peek()?.let { ensureListenerAttached(it) }
    }

    override fun onDestroy() {
        running = false
        attachedHolder?.let { prev ->
            runCatching { prev.backend.exoPlayer.removeListener(engineListener) }
        }
        attachedHolder = null
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // G28-08: never create the process engine just to decide whether this service has work.
        // A sticky restart with no intent and no live holder must stop without leaving an
        // ownerless ExoPlayer behind.
        val peek = com.skplayer.app.playback.PlaybackEngineHolder.peek()
        val hasMedia = peek != null &&
            runCatching { peek.backend.exoPlayer.mediaItemCount > 0 }.getOrDefault(false)
        if (NotificationServicePolicy.shouldStopWithoutWork(
                hasLiveEngine = peek != null,
                hasIntent = intent != null,
                hasMedia = hasMedia,
            )
        ) {
            // Android 8+ contract: if this service was started via startForegroundService() right
            // before the engine was released, calling stopSelf() without startForeground() throws
            // ForegroundServiceDidNotStartInTimeException. Satisfy the contract and exit cleanly.
            runCatching {
                startForeground(NOTIFICATION_ID, buildNotification("SK Player", false))
                stopForeground(STOP_FOREGROUND_REMOVE)
            }
            stopSelf()
            return START_NOT_STICKY
        }
        val live = peek!!
        ensureListenerAttached(live)
        running = true
        // Take the foreground on the very first call, before any player work, so the platform
        // deadline can never be missed.
        val playing = runCatching { live.isPlaying() }.getOrDefault(false)
        startForeground(NOTIFICATION_ID, buildNotification(title(), playing))

        when (intent?.action) {
            ACTION_PLAY_PAUSE -> {
                val playingNow = runCatching { live.backend.exoPlayer.isPlaying }.getOrDefault(false)
                if (playingNow) live.backend.exoPlayer.pause() else live.backend.exoPlayer.play()
                refresh()
            }

            ACTION_NEXT -> {
                runCatching { live.queue.next() }
                refresh()
            }

            ACTION_PREVIOUS -> {
                runCatching { live.queue.previous() }
                refresh()
            }

            ACTION_STOP -> {
                runCatching { live.backend.exoPlayer.pause() }
                live.queue.saveNow()
                stopSelf()
                // G11-04: only release the engine when no player screen is attached. Releasing a
                // holder that a visible activity is still driving left that screen pointing at a
                // released player.
                if (runCatching { live.ownerCount() == 0 }.getOrDefault(false)) {
                    runCatching { live.release() }
                }
            }
        }
        // START_NOT_STICKY: background audio is a user-visible session, not something to resurrect
        // after a kill with no intent and no media.
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun title(): String {
        val peek = com.skplayer.app.playback.PlaybackEngineHolder.peek() ?: return "SK Player"
        val id = runCatching { peek.backend.exoPlayer.currentMediaItem?.mediaMetadata?.title }.getOrNull()
        return com.skplayer.app.data.UriSafety.safeLabel(id?.toString(), "SK Player")
    }

    /** Re-renders the notification after an action (the next ticker update also does this). */
    private fun refresh() {
        val peek = com.skplayer.app.playback.PlaybackEngineHolder.peek() ?: return
        val playing = runCatching { peek.backend.exoPlayer.isPlaying }.getOrDefault(false)
        runCatching {
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .notify(NOTIFICATION_ID, buildNotification(title(), playing))
        }
    }

    private fun pendingService(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, Player4NotificationService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun action(action: String, requestCode: Int, iconRes: Int, label: String): Notification.Action =
        Notification.Action.Builder(
            Icon.createWithResource(this, iconRes), label, pendingService(action, requestCode),
        ).build()

    private fun buildNotification(title: String, playing: Boolean): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, Player4Activity::class.java)
                // G17-02: tapping the notification body must re-attach to what is playing, not load
                // the first library item over it.
                .putExtra(Player4Activity.EXTRA_ADOPT, true)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        // Independent emulator test (preview.6): a plain notification only shows 3 action buttons
        // on Android 11 — the shade rendered PREVIOUS / PAUSE / NEXT and the Stop action could not
        // be reached at all. MediaStyle keeps the 3 compact controls and shows the full action row
        // (including Stop) when expanded, which is the platform's own media-notification contract.
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(if (playing) "Playing in the background" else "Paused")
            .setContentIntent(open)
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setSound(null)
            .setVibrate(null)
            .setDefaults(0)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setStyle(Notification.MediaStyle().setShowActionsInCompactView(0, 1, 2))
            // Swiping away a paused notification also stops the session instead of leaving the
            // service and engine running with no way to reach them.
            .setDeleteIntent(pendingService(ACTION_STOP, 4))
            .addAction(
                action(ACTION_PREVIOUS, 1, android.R.drawable.ic_media_previous, "Previous"),
            )
            .addAction(
                action(
                    ACTION_PLAY_PAUSE, 2,
                    if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    if (playing) "Pause" else "Play",
                ),
            )
            .addAction(action(ACTION_NEXT, 3, android.R.drawable.ic_media_next, "Next"))
            .addAction(
                action(ACTION_STOP, 4, android.R.drawable.ic_menu_close_clear_cancel, "Stop"),
            )
        return builder.build()
    }

    private fun createChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Playback", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Playback controls while the player is in the background"
                setShowBadge(false)
            },
        )
    }

    companion object {
        /** G28-02: true while a foreground background-audio service is actually running. */
        @Volatile
        var running: Boolean = false
            private set

        private const val CHANNEL_ID = "sk_player_playback"
        private const val NOTIFICATION_ID = 4201
        private const val ACTION_PLAY_PAUSE = "com.skplayer.app.NOTIF_PLAY_PAUSE"
        private const val ACTION_NEXT = "com.skplayer.app.NOTIF_NEXT"
        private const val ACTION_PREVIOUS = "com.skplayer.app.NOTIF_PREVIOUS"
        private const val ACTION_STOP = "com.skplayer.app.NOTIF_STOP"

        /** Starts (or refreshes) the foreground notification. Safe to call repeatedly. */
        fun show(context: Context) {
            if (!canPost(context)) return
            // Do not start a foreground service when no live engine exists.
            if (com.skplayer.app.playback.PlaybackEngineHolder.peek() == null) return
            // G16-01: a rejected start must not look like success; report it instead of
            // pretending background audio is running.
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, Player4NotificationService::class.java),
                )
            }.onFailure {
                android.util.Log.w("SkNotifService", "media service start failed: ${it.javaClass.simpleName}")
            }
        }

        fun hide(context: Context) {
            runCatching { context.stopService(Intent(context, Player4NotificationService::class.java)) }
        }

        /** True when the app may post the notification (Android 13+ needs the user's grant). */
        fun canPost(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < 33) return true
            return ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }
}

/** Pure lifecycle decision for [Player4NotificationService], unit tested on the JVM. */
object NotificationServicePolicy {
    fun shouldStopWithoutWork(
        hasLiveEngine: Boolean,
        hasIntent: Boolean,
        hasMedia: Boolean,
    ): Boolean = !hasLiveEngine || (!hasIntent && !hasMedia)
}
