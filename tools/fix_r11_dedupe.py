import io

p = 'app/src/main/java/com/skplayer/app/service/PlaybackService.kt'
s = io.open(p, encoding='utf-8').read()

start = s.index('    override fun onDestroy() {')
end = s.index('        super.onDestroy()', start) + len('        super.onDestroy()\n    }')

new = '''    override fun onDestroy() {
        mediaSession?.run {
            release()
            mediaSession = null
        }
        // R10-01: no `peek()` fallback — the service acts only on the instance it claimed while
        // constructing the session, so a dying service can never destroy a player that belongs
        // to the activity or to a service instance that is starting up.
        //
        // R11-01: this used to repeat the detach-and-decide sequence that dropOwnership()
        // already implements. Two copies of an ownership teardown is exactly how the earlier
        // bugs reappear, so destruction now delegates to the single helper.
        dropOwnership()
        super.onDestroy()
    }'''

s = s[:start] + new + s[end:]
io.open(p, 'w', encoding='utf-8').write(s)
print("onDestroy delegates to dropOwnership(); one teardown path only")
