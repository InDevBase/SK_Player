import io

p = 'app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt'
s = io.open(p, encoding='utf-8').read()

old = '''    private fun capture(step: Int, name: String, manifest: StringBuilder) {
        val bitmap: Bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        val file = File(shotDir(), "%02d-%s.png".format(step, name))
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        manifest.appendLine("%02d-%s.png\\t${bitmap.width}x${bitmap.height}\\t$name")
    }'''
new = '''    private fun capture(step: Int, name: String, manifest: StringBuilder) {
        val bitmap: Bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        val fileName = "%02d-%s.png".format(step, name)
        // Kept in the app's own directory for a local look ...
        FileOutputStream(File(shotDir(), fileName)).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        // ... and published to the public Pictures collection, because Gradle uninstalls the app
        // right after the run and `adb pull`/`run-as` then have nothing to read.
        publishToPictures(bitmap, fileName)
        manifest.appendLine("$fileName\\t${bitmap.width}x${bitmap.height}\\t$name")
    }

    /** Writes the PNG through MediaStore so the host can pull it after the test process ends. */
    private fun publishToPictures(bitmap: Bitmap, fileName: String) {
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SKPlayerQA")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return
            resolver.openOutputStream(uri)?.use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                null,
                null,
            )
        }
    }'''
assert old in s
s = s.replace(old, new, 1)
s = s.replace('import android.graphics.Bitmap\n',
              'import android.content.ContentValues\nimport android.graphics.Bitmap\nimport android.provider.MediaStore\n', 1)
io.open(p, 'w', encoding='utf-8').write(s)
print("screenshots are published to Pictures/SKPlayerQA via MediaStore")
