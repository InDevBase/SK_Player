package com.skplayer.app

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saves still captures of the player into a dedicated SK Player Captures album.
 *
 * On Android 10+ the album lives in the public Pictures collection. On older
 * devices it is written to the app-scoped Pictures directory, which needs no
 * storage permission and is still shareable through FileProvider.
 */
object ScreenshotStore {

    const val ALBUM = "SK Player Captures"

    fun save(context: Context, bitmap: Bitmap): Uri? {
        // Millisecond precision: two captures in the same second must not
        // overwrite each other (pre-Q) or fight over one MediaStore name.
        val fileName = "SKPlayer_${
            SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        }.png"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveToMediaStore(context, bitmap, fileName)
        } else {
            saveToAppPictures(context, bitmap, fileName)
        }
    }

    fun share(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share screenshot"))
        }
    }

    private fun saveToMediaStore(context: Context, bitmap: Bitmap, fileName: String): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/$ALBUM",
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = runCatching {
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull() ?: return null

        val written = runCatching {
            resolver.openOutputStream(uri)?.use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            } ?: false
        }.getOrDefault(false)

        if (!written) {
            runCatching { resolver.delete(uri, null, null) }
            return null
        }

        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        // S-15: if publishing fails the row would stay IS_PENDING forever —
        // invisible in the gallery but still occupying space. Remove it.
        val published = runCatching { resolver.update(uri, values, null, null) }
            .getOrDefault(0) > 0
        if (!published) {
            runCatching { resolver.delete(uri, null, null) }
            return null
        }
        return uri
    }

    private fun saveToAppPictures(context: Context, bitmap: Bitmap, fileName: String): Uri? {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: return null
        val dir = File(base, ALBUM).apply { mkdirs() }
        val file = File(dir, fileName)
        val written = runCatching {
            file.outputStream().use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
        }.getOrDefault(false)
        if (!written) return null
        return runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
        }.getOrNull()
    }
}
