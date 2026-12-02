import io

# ---------- (a) service ownership: never release an engine that is still playing ----------
p = 'app/src/main/java/com/skplayer/app/service/PlaybackService.kt'
s = io.open(p, encoding='utf-8').read()
old = """        // The engine is process-scoped; releasing it here is what makes "background
        // audio off" stop when the service goes away. `peek()` is mandatory: `get()`
        // would *create* a player while the service is being destroyed (audit).
        PlaybackEngineHolder.peek()?.release()"""
new = """        // The engine is process-scoped. `peek()` is mandatory: `get()` would *create*
        // a player while the service is being destroyed (audit R2-01).
        //
        // Ownership (audit round 4): the service must not release an engine that is
        // still playing, because the activity may still be showing it. Releasing here
        // would leave the player screen bound to a released player. When playback is
        // idle the service is the last user, so it releases the engine and any effects.
        val holder = PlaybackEngineHolder.peek()
        if (holder != null && !holder.isPlaying()) {
            holder.release()
        }"""
if old in s:
    s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('(a) service destruction no longer releases a playing engine')

# ---------- holder exposes isPlaying for the ownership decision ----------
p2 = 'app/src/main/java/com/skplayer/app/playback/PlaybackEngineHolder.kt'
t = io.open(p2, encoding='utf-8').read()
anchor = "    fun isClosed(): Boolean = closed"
add = """    fun isClosed(): Boolean = closed

    /** True while the engine is actually playing; read on the app thread only. */
    fun isPlaying(): Boolean =
        !closed && runCatching { backend.exoPlayer.isPlaying }.getOrDefault(false)
"""
if anchor in t and 'fun isPlaying()' not in t:
    t = t.replace(anchor, add, 1)
io.open(p2, 'w', encoding='utf-8').write(t)
print('holder.isPlaying added')

# ---------- (c) notification title: pass the real display name into the request ----------
p3 = 'app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt'
u = io.open(p3, encoding='utf-8').read()
old3 = """            MediaRequest(
                uri = playUri.toString(),
                startPositionMs = startMs.coerceAtLeast(0L),
                subtitleUri = subtitle?.toString(),
            ),"""
new3 = """            MediaRequest(
                uri = playUri.toString(),
                startPositionMs = startMs.coerceAtLeast(0L),
                subtitleUri = subtitle?.toString(),
                // Audit round 4: the notification and the now-playing bar get the
                // library's display name, never the URI.
                title = title,
            ),"""
if old3 in u:
    u = u.replace(old3, new3, 1)
io.open(p3, 'w', encoding='utf-8').write(u)
print('(c) display title passed to the engine')
