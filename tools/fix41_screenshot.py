import io

p = 'app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt'
s = io.open(p, encoding='utf-8').read()

old = '''    private fun dumpHierarchy(name: String) {
        runCatching {
            val f = ParcelFileDescriptor.open(
                File(shotDir(), "$name.xml"),
                ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY,
            )
            device.dumpWindowHierarchy(f)
            f.close()
        }
    }'''
new = '''    /** Raw view hierarchy per screen: objective evidence for the visual audit. */
    private fun dumpHierarchy(name: String) {
        runCatching { device.dumpWindowHierarchy(File(shotDir(), "$name.xml")) }
    }'''
assert old in s
s = s.replace(old, new, 1)
s = s.replace("import android.os.ParcelFileDescriptor\n", "")
io.open(p, 'w', encoding='utf-8').write(s)
print("hierarchy dump fixed")
