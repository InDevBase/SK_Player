import io

# 1. service: reject untrusted controllers
p = 'app/src/main/java/com/skplayer/app/service/PlaybackService.kt'
s = io.open(p, encoding='utf-8').read()
anchor = "        override fun onPlaybackResumption("
add = '''        /**
         * Only system controllers (lock screen, Bluetooth, Android Auto) and our own
         * app may control playback. The service has to be exported for the system to
         * find the session, so the restriction belongs here, not in the manifest.
         */
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val allowed = controller.isTrusted || controller.packageName == packageName
            return if (allowed) {
                super.onConnect(session, controller)
            } else {
                MediaSession.ConnectionResult.reject()
            }
        }

'''
if anchor in s and 'override fun onConnect(' not in s:
    s = s.replace(anchor, add + anchor, 1)
io.open(p, 'w', encoding='utf-8').write(s)

# 2. manifest: documented lint exception for the required export
p2 = 'app/src/main/AndroidManifest.xml'
m = io.open(p2, encoding='utf-8').read()
old = '''        <service
            android:name=".service.PlaybackService"
            android:exported="true"
            android:foregroundServiceType="mediaPlayback">'''
new = '''        <!-- Exported because Media3 requires the
             androidx.media3.session.MediaSessionService intent filter for system
             controllers (lock screen, Bluetooth, Android Auto). Access is restricted
             in PlaybackService.SessionCallback.onConnect, which rejects every
             controller that is neither trusted nor our own package. -->
        <service
            android:name=".service.PlaybackService"
            android:exported="true"
            tools:ignore="ExportedService"
            android:foregroundServiceType="mediaPlayback">'''
if old in m:
    m = m.replace(old, new, 1)
io.open(p2, 'w', encoding='utf-8').write(m)
print('controller restriction + manifest comment')
