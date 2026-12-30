package com.skplayer.app.ui

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Two decode targets: 50 dp folder previews and 132 dp video rows/rail cards. */
enum class ThumbnailSize(val width: Int, val height: Int) {
    Small(192, 108),
    Row(384, 216),
}

internal object ThumbnailCache {
    private val lock = Any()
    private val maxBytes = computeBudgetBytes(Runtime.getRuntime().maxMemory())
    private val cache = object : LruCache<String, Bitmap>(maxBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    internal fun computeBudgetBytes(maxHeapBytes: Long): Int {
        val tenth = (maxHeapBytes / 10L).coerceIn(8L * 1024L * 1024L, 24L * 1024L * 1024L)
        return tenth.toInt()
    }

    fun get(key: String): Bitmap? = synchronized(lock) { cache.get(key) }
    fun put(key: String, bitmap: Bitmap) = synchronized(lock) { cache.put(key, bitmap) }

    /** Releases memory gracefully under OS memory pressure (ComponentCallbacks2). */
    fun trimForMemoryLevel(level: Int) {
        synchronized(lock) {
            if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
                cache.evictAll()
            } else if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
                cache.trimToSize(maxBytes / 2)
            }
        }
    }
}

private fun decodeThumbnail(context: Context, uri: Uri, size: Size): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        context.contentResolver.loadThumbnail(uri, size, null)
    } else {
        val id = ContentUris.parseId(uri)
        MediaStore.Video.Thumbnails.getThumbnail(
            context.contentResolver,
            id,
            MediaStore.Video.Thumbnails.MINI_KIND,
            null,
        )
    }
}.getOrNull()

/**
 * Loads thumbnails off the main thread with a hard concurrency bound: at most
 * [MAX_CONCURRENT_DECODES] MediaStore decodes run at once, so a fast fling cannot launch dozens of
 * decodes together and starve the UI thread. Requests are cancelled when their row leaves the
 * composition, and decoded bitmaps are shared through a byte-bounded [LruCache] (separate cache
 * entries for the 50 dp folder preview and the 132 dp row/rail size).
 */
object ThumbnailLoader {
    private const val MAX_CONCURRENT_DECODES = 3

    private val permits = Semaphore(MAX_CONCURRENT_DECODES)

    suspend fun load(context: Context, uri: Uri, size: ThumbnailSize): Bitmap? {
        val cacheKey = "${uri}@${size.width}x${size.height}"
        ThumbnailCache.get(cacheKey)?.let { return it }
        val appContext = context.applicationContext
        return withContext(Dispatchers.IO) {
            permits.withPermit {
                ThumbnailCache.get(cacheKey) ?: decodeThumbnail(
                    appContext,
                    uri,
                    Size(size.width, size.height),
                )?.also { ThumbnailCache.put(cacheKey, it) }
            }
        }
    }
}

@Composable
fun VideoThumbnail(
    uri: Uri,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    size: ThumbnailSize = ThumbnailSize.Row,
) {
    val context = LocalContext.current
    val key = "${uri}@${size.width}x${size.height}"
    var bitmap by remember(key) { mutableStateOf(ThumbnailCache.get(key)) }

    LaunchedEffect(key) {
        if (bitmap == null) {
            val loaded = ThumbnailLoader.load(context, uri, size)
            if (loaded != null) bitmap = loaded
        }
    }

    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier.fillMaxSize(),
        )
    } else {
        Box(
            modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
