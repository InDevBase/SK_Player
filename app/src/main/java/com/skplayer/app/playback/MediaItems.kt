package com.skplayer.app.playback

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.core.net.toUri

/**
 * Builds the `MediaItem` for a request, so every path creates identical items
 * (media id, subtitle configuration, MIME and display title).
 *
 * Audit P3-05: the **display title** is set here, from a sanitised label — never the
 * raw URI — so the notification, the lock screen and the now-playing bar can show a
 * name without ever exposing a path, a query string or a token.
 */
object MediaItems {

    fun of(request: MediaRequest): MediaItem {
        val uri = request.uri.toUri()
        val builder = MediaItem.Builder()
            .setUri(uri)
            .setMediaId(request.uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(displayTitle(request.uri, request.title))
                    .build(),
            )
        request.subtitleUri?.let { subtitle ->
            builder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(subtitle.toUri())
                        .setMimeType(request.subtitleMime ?: SubtitleMime.of(subtitle))
                        .setLanguage("und")
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build(),
                ),
            )
        }
        return builder.build()
    }

    fun of(
        uri: String,
        subtitleUri: String? = null,
        title: String? = null,
        subtitleMime: String? = null,
    ): MediaItem = of(
        MediaRequest(
            uri = uri,
            subtitleUri = subtitleUri,
            subtitleMime = subtitleMime,
            title = title,
        ),
    )

    /**
     * A safe name for an item: the caller's title when it has one, otherwise a
     * label derived from the URI with the query, fragment and credentials removed
     * ([UriSafety.safeLabel] already implements that rule).
     */
    fun displayTitle(uri: String, title: String? = null): String {
        title?.takeIf { it.isNotBlank() }?.let { return it }
        // Pure string handling on purpose: no Uri allocation and testable on the JVM.
        // The query and fragment are dropped first (they carry tokens), then any
        // user-info before the host, so credentials can never reach a notification.
        val withoutQuery = uri.substringBefore('?').substringBefore('#')
        val authorityAndPath = if (withoutQuery.contains("://")) {
            withoutQuery.substringAfter("://").substringAfterLast('@')
        } else {
            withoutQuery
        }
        val segments = authorityAndPath.split('/').filter { it.isNotBlank() }
        val fileName = segments.lastOrNull()?.takeIf { candidate ->
            candidate.length > 1 && candidate.any { it.isLetter() }
        }
        val host = segments.firstOrNull()?.takeIf { it.contains('.') }
        val name = fileName ?: host ?: segments.firstOrNull() ?: "Video"
        return name.take(64)
    }
}

/**
 * Explicit ownership transitions (audit P3-02).
 *
 * The owner is process state, so the transition happens in one place: the previous
 * engine is released **before** the new owner is used, the service is started only
 * for [EngineOwner.BACKGROUND], and stopping background audio releases the engine so
 * a later local screen cannot inherit it.
 */
@androidx.media3.common.util.UnstableApi
object PlaybackOwnership {

    @Volatile
    private var owner: EngineOwner = EngineOwner.NONE

    fun current(): EngineOwner = owner

    /** Performs the transition to [to] and returns what changed. */
    fun reconcile(
        context: Context,
        to: EngineOwner,
        startService: (Context) -> Unit,
        stopService: (Context) -> Unit,
    ): PlaybackOwnershipPolicy.Transition {
        val transition = PlaybackOwnershipPolicy.next(owner, to)
        // The order comes from the tested policy: the service holds a MediaSession over
        // the engine's player, so it must stop before the engine is released.
        PlaybackOwnershipPolicy.steps(transition).forEach { step ->
            when (step) {
                PlaybackOwnershipPolicy.Step.STOP_SERVICE -> runCatching { stopService(context) }
                PlaybackOwnershipPolicy.Step.RELEASE_ENGINE ->
                    PlaybackEngineHolder.releaseIfCreated()
                PlaybackOwnershipPolicy.Step.START_SERVICE -> runCatching { startService(context) }
            }
        }
        owner = to
        return transition
    }

    /** Leaving the player screen: a local owner ends, a background owner continues. */
    fun onScreenExit() {
        owner = PlaybackOwnershipPolicy.ownerOnScreenExit(owner)
    }

    /** Test hook. */
    fun resetForTest() {
        owner = EngineOwner.NONE
    }
}
