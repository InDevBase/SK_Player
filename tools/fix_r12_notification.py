import io

p = 'app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt'
s = io.open(p, encoding='utf-8').read()

old = '''                onBackgroundAudio = { enabled -> BackgroundPlayback.setEnabled(context, enabled) },'''
new = '''                onBackgroundAudio = { enabled ->
                    BackgroundPlayback.setEnabled(context, enabled)
                    // R12-01: the manifest declares POST_NOTIFICATIONS but nothing ever asked
                    // for it, so on Android 13+ the media notification could be withheld while
                    // the service ran. Ask at the moment the user opts in, never at launch.
                    if (enabled) requestNotificationPermissionOnce(context)
                },'''
assert old in s
s = s.replace(old, new, 1)

helper = '''
/**
 * Asks for the runtime notification permission the first time background audio is enabled
 * (R12-01). Only ever triggered by the user's own opt-in, never at launch.
 */
private fun requestNotificationPermissionOnce(context: android.content.Context) {
    if (android.os.Build.VERSION.SDK_INT < 33) return
    val activity = context.findActivity() ?: return
    val granted = androidx.core.content.ContextCompat.checkSelfPermission(
        activity,
        android.Manifest.permission.POST_NOTIFICATIONS,
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    if (granted) return
    androidx.core.app.ActivityCompat.requestPermissions(
        activity,
        arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
        NOTIFICATION_PERMISSION_REQUEST,
    )
}

private const val NOTIFICATION_PERMISSION_REQUEST = 4711

/** The activity behind a Compose [android.content.Context] wrapper, if there is one. */
private fun android.content.Context.findActivity(): android.app.Activity? {
    var current: android.content.Context? = this
    while (current is android.content.ContextWrapper) {
        if (current is android.app.Activity) return current
        current = current.baseContext
    }
    return current as? android.app.Activity
}
'''
s = s.rstrip() + "\n" + helper
io.open(p, 'w', encoding='utf-8').write(s)
print("notification permission requested on opt-in, with an activity lookup")
