package com.skplayer.app.data

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

data class VideoItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAddedMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val bucket: String? = null,
    /** MediaStore BUCKET_ID: stable folder identity (P3-003). */
    val bucketId: Long? = null,
    /** Relative folder path on API 29+ (used for subtitle sidecar matching). */
    val relativePath: String? = null,
)

/**
 * Why a library scan produced no usable list (audit 4.1, D-03/D-04).
 *
 * The screen used to show one generic "check storage permission" message for every failure,
 * because the repository threw a single `IllegalStateException` and dropped the real exception
 * with `runCatching { }.getOrNull()`. These reasons let the UI name the actual cause.
 */
enum class LibraryFailureReason {
    /** The app may not read media: permission missing, revoked, or partial access lost. */
    PERMISSION,

    /** MediaStore answered with an error or threw while reading rows. */
    QUERY_FAILED,

    /** The scan could not be started (no cursor, no volume on this device). */
    UNAVAILABLE,
}

class LibraryScanException(val reason: LibraryFailureReason, cause: Throwable? = null) :
    Exception(reason.name, cause)

/** Pure mapping from a thrown error to the reason the UI shows (unit-tested). */
object LibraryFailures {
    fun reasonFor(failure: Throwable): LibraryFailureReason = when (failure) {
        is LibraryScanException -> failure.reason
        is SecurityException -> LibraryFailureReason.PERMISSION
        is NullPointerException -> LibraryFailureReason.UNAVAILABLE
        else -> LibraryFailureReason.QUERY_FAILED
    }
}

object VideoRepository {

    @Volatile
    private var cached: List<VideoItem>? = null

    /** Last scanned library, so returning from the player is instant. */
    fun cachedVideos(): List<VideoItem>? = cached

    /** Drops the cache so the next screen load re-queries MediaStore (P3-012). */
    fun invalidate() {
        cached = null
    }

    fun loadVideos(context: Context): List<VideoItem> {
        val collection = collectionUri()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.BUCKET_ID,
            if (Build.VERSION.SDK_INT >= 29) MediaStore.Video.Media.RELATIVE_PATH else MediaStore.Video.Media.DATA,
        )
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"
        // API 29+: a row that is still being written is not playable yet.
        val pendingSelection = if (Build.VERSION.SDK_INT >= 29) {
            "${MediaStore.Video.Media.IS_PENDING} = 0"
        } else {
            null
        }

        val cursor = queryLibrary(context, collection, projection, pendingSelection, sortOrder)
        val result = LinkedHashMap<Long, VideoItem>()
        var skipped = 0
        cursor.use { c ->
            // Only the id is truly mandatory. Every other column is optional: several OEM
            // providers (and the Download volume on some 13/14 builds) omit DURATION, SIZE,
            // WIDTH, HEIGHT or BUCKET_ID, and `getColumnIndexOrThrow` on any of them used to
            // abort the whole scan - the reported "Download has 2 videos but cannot be opened"
            // defect (audit 4.1, D-02).
            val idCol = c.getColumnIndex(MediaStore.Video.Media._ID)
            if (idCol < 0) {
                throw LibraryScanException(
                    LibraryFailureReason.QUERY_FAILED,
                    IllegalStateException("provider omitted the _ID column"),
                )
            }
            val nameCol = c.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
            val durCol = c.getColumnIndex(MediaStore.Video.Media.DURATION)
            val sizeCol = c.getColumnIndex(MediaStore.Video.Media.SIZE)
            val dateCol = c.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
            val widthCol = c.getColumnIndex(MediaStore.Video.Media.WIDTH)
            val heightCol = c.getColumnIndex(MediaStore.Video.Media.HEIGHT)
            val bucketCol = c.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val bucketIdCol = c.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
            val pathCol = c.getColumnIndex(
                if (Build.VERSION.SDK_INT >= 29) MediaStore.Video.Media.RELATIVE_PATH else MediaStore.Video.Media.DATA
            )

            while (c.moveToNext()) {
                // A single unreadable row must not cost the user the rest of the library.
                val item = runCatching {
                    val id = c.getLong(idCol)
                    val name = if (nameCol >= 0) c.getString(nameCol) else null
                    VideoItem(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        name = name?.takeIf { it.isNotBlank() } ?: "Video",
                        durationMs = if (durCol >= 0 && !c.isNull(durCol)) c.getLong(durCol) else 0L,
                        sizeBytes = if (sizeCol >= 0 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L,
                        dateAddedMs = if (dateCol >= 0 && !c.isNull(dateCol)) {
                            c.getLong(dateCol) * 1000L
                        } else {
                            0L
                        },
                        width = if (widthCol >= 0 && !c.isNull(widthCol)) c.getInt(widthCol) else 0,
                        height = if (heightCol >= 0 && !c.isNull(heightCol)) c.getInt(heightCol) else 0,
                        bucket = if (bucketCol >= 0) c.getString(bucketCol) else null,
                        bucketId = if (bucketIdCol >= 0 && !c.isNull(bucketIdCol)) {
                            c.getLong(bucketIdCol)
                        } else {
                            null
                        },
                        relativePath = if (pathCol >= 0 && !c.isNull(pathCol)) {
                            c.getString(pathCol)?.let { raw ->
                                if (Build.VERSION.SDK_INT >= 29) raw else raw.substringBeforeLast('/', "").trimEnd('/') + "/"
                            }
                        } else {
                            null
                        },
                    )
                }.getOrNull()
                if (item != null) result[item.id] = item else skipped++
            }
        }
        if (skipped > 0 && result.isEmpty()) {
            throw LibraryScanException(
                LibraryFailureReason.QUERY_FAILED,
                IllegalStateException("$skipped row(s) could not be read"),
            )
        }
        val videos = result.values.toList()
        cached = videos
        // Bounded resume history; this runs on the IO scan thread.
        PlaybackHistory.prune(context)
        return videos
    }

    /** The MediaStore volume this scan reads (external, all volumes, on API 29+). */
    fun collectionUri(): Uri = if (Build.VERSION.SDK_INT >= 29) {
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    } else {
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    }

    /**
     * Runs the query, retrying without the `IS_PENDING` filter once if a provider rejects it,
     * and converts every failure into a [LibraryScanException] that names the real cause.
     */
    private fun queryLibrary(
        context: Context,
        collection: Uri,
        projection: Array<String>,
        pendingSelection: String?,
        sortOrder: String,
    ): Cursor {
        try {
            return context.contentResolver.query(collection, projection, pendingSelection, null, sortOrder)
                ?: throw LibraryScanException(
                    LibraryFailureReason.UNAVAILABLE,
                    IllegalStateException("provider returned no cursor"),
                )
        } catch (security: SecurityException) {
            throw LibraryScanException(LibraryFailureReason.PERMISSION, security)
        } catch (first: Throwable) {
            if (first is LibraryScanException) throw first
            if (pendingSelection == null) throw classify(first)
            // Retry unfiltered: some providers do not understand IS_PENDING.
            try {
                return context.contentResolver.query(collection, projection, null, null, sortOrder)
                    ?: throw classify(first)
            } catch (security: SecurityException) {
                throw LibraryScanException(LibraryFailureReason.PERMISSION, security)
            } catch (second: Throwable) {
                throw if (second is LibraryScanException) second else classify(second)
            }
        }
    }

    private fun classify(failure: Throwable): LibraryScanException =
        LibraryScanException(LibraryFailures.reasonFor(failure), failure)
}
