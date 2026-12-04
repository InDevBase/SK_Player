"""Session 31: the manifest was published three times, and rows below the fold were tapped blind.

Run 47307809789 reached 33 verified PNGs but its published manifest carried only 17 rows. That
was not a capture problem: publishText() inserted a fresh MediaStore row on every test, so the
three chapters wrote manifest.txt, manifest (1).txt and manifest (2).txt, and L12 read the stale
first one and counted 29 images as unlisted - correctly, because the manifest it could see did not
name them. Publishing now updates the existing entry.

The five remaining failures share one cause, the H8 family again: settings-sheet rows below the
fold (Subtitle timing, Equalizer, A-B repeat) are in the tree but their bounds sit outside the
320x640 window, so tapping them scrolled nothing and opened nothing - reported honestly as "row
present but no sheet". Rows are now scrolled and their visible bounds proven before the tap.

Six more genuinely different states are added where the sheet has them: the Network section, the
1.75x speed, 1:1 aspect, and one preset inside each of the subtitle-style, audio-timing and
equalizer sheets - each a selection that moves a marker or changes the screen.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

# ---------------------------------------------------------------- A. publish by updating, not inserting
old_text_pub = '''    private fun publishText(fileName: String, content: String) {
        // MediaStore.Downloads exists from API 29; on 26-28 the private copy in dir() is what the
        // harness pulls, so there is nothing extra to do.
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/SKPlayerQA")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
        }
    }'''

new_text_pub = '''    private fun publishText(fileName: String, content: String) {
        // MediaStore.Downloads exists from API 29; on 26-28 the private copy in dir() is what the
        // harness pulls, so there is nothing extra to do.
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return
        runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/SKPlayerQA")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            // Update the row this file already owns. Inserting a new one every chapter left
            // manifest.txt, manifest (1).txt and manifest (2).txt behind, and the audit read the
            // stale first file - so 33 verified images were reported as 17 rows and 29 unlisted.
            val existing = existingMediaStoreEntry(resolver, fileName, "Download/SKPlayerQA/")
            val uri = existing ?: resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
            resolver.update(
                uri,
                ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                },
                null,
                null,
            )
        }
    }

    /** The MediaStore row already holding [fileName] in [relativePath], if there is one. */
    private fun existingMediaStoreEntry(
        resolver: android.content.ContentResolver,
        fileName: String,
        relativePath: String,
    ): android.net.Uri? = runCatching {
        val where = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND " +
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        resolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.MediaColumns._ID),
            where,
            arrayOf(fileName, relativePath),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                android.content.ContentUris.withAppendedId(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    cursor.getLong(0),
                )
            } else {
                null
            }
        }
    }.getOrNull()'''

assert old_text_pub in src
src = src.replace(old_text_pub, new_text_pub, 1)

old_bytes_pub = '''    private fun publishBytes(bytes: ByteArray, fileName: String) {
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SKPlayerQA")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                null,
                null,
            )
        }
    }'''

new_bytes_pub = '''    private fun publishBytes(bytes: ByteArray, fileName: String) {
        runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SKPlayerQA")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            // Same rule as the manifest: a re-run replaces its own image instead of leaving a
            // "name (1).png" that no manifest row can ever cover.
            val existing = existingPictureEntry(resolver, fileName)
            val uri = existing ?: resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                null,
                null,
            )
        }
    }

    private fun existingPictureEntry(
        resolver: android.content.ContentResolver,
        fileName: String,
    ): android.net.Uri? = runCatching {
        val where = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND " +
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        resolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.MediaColumns._ID),
            where,
            arrayOf(fileName, "Pictures/SKPlayerQA/"),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                android.content.ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    cursor.getLong(0),
                )
            } else {
                null
            }
        }
    }.getOrNull()'''

assert old_bytes_pub in src
src = src.replace(old_bytes_pub, new_bytes_pub, 1)

open(PATH, "w").write(src)
print("A ok")
