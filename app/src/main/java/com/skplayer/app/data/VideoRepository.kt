package com.skplayer.app.data

import android.content.ContentUris
import android.content.Context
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
)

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
        val result = LinkedHashMap<Long, VideoItem>()
        val collection = if (Build.VERSION.SDK_INT >= 29) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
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
        )
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"
        // API 29+: a row that is still being written is not playable yet.
        val pendingSelection = if (Build.VERSION.SDK_INT >= 29) {
            "${MediaStore.Video.Media.IS_PENDING} = 0"
        } else {
            null
        }

        fun query(selection: String?) = runCatching {
            context.contentResolver.query(collection, projection, selection, null, sortOrder)
        }.getOrNull()

        val cursor = (
            query(pendingSelection) ?: run {
                // Some providers reject IS_PENDING; fall back to an unfiltered scan.
                if (pendingSelection != null) query(null) else null
            }
            ) ?: throw IllegalStateException("The media library could not be read")

        cursor.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
            val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
            val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
            val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val bucketIdCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol) ?: "Video"
                val duration = if (durCol >= 0) cursor.getLong(durCol) else 0L
                val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                val addedSeconds = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                val width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                val height = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                val bucket = if (bucketCol >= 0) cursor.getString(bucketCol) else null
                val bucketId = if (bucketIdCol >= 0 && !cursor.isNull(bucketIdCol)) {
                    cursor.getLong(bucketIdCol)
                } else {
                    null
                }
                val uri = ContentUris.withAppendedId(collection, id)
                // De-duplicate by MediaStore id (P3-019).
                result[id] = VideoItem(
                    id = id,
                    uri = uri,
                    name = name,
                    durationMs = duration,
                    sizeBytes = size,
                    dateAddedMs = addedSeconds * 1000L,
                    width = width,
                    height = height,
                    bucket = bucket,
                    bucketId = bucketId,
                )
            }
        }
        val videos = result.values.toList()
        cached = videos
        // Bounded resume history; this runs on the IO scan thread.
        PlaybackHistory.prune(context)
        return videos
    }
}
