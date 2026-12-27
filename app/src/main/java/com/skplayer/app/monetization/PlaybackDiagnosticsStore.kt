package com.skplayer.app.monetization

import android.content.Context
import androidx.core.content.edit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Device-local snapshot of the last playback session for the Premium diagnostics page.
 *
 * Only technical values are stored (clip title, decoder, counters); nothing is uploaded.
 */
class PlaybackDiagnosticsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("sk_playback_diag", Context.MODE_PRIVATE)

    fun save(snapshot: Map<String, String>) {
        prefs.edit {
            snapshot.forEach { (key, value) -> putString(key, value.take(400)) }
            putLong("updated_at", System.currentTimeMillis())
        }
    }

    /**
     * Coalescing background writer: playback reports a snapshot from its ticker and the latest
     * one is written on a single daemon thread, so the UI thread never waits for prefs I/O.
     */
    fun saveAsync(snapshot: Map<String, String>) {
        pending.set(snapshot)
        if (queued.compareAndSet(false, true)) {
            runCatching { executor.execute(drain) }
        }
    }

    private val drain = Runnable {
        queued.set(false)
        pending.getAndSet(null)?.let { latest -> runCatching { save(latest) } }
    }

    private companion object {
        val executor: java.util.concurrent.ExecutorService =
            java.util.concurrent.Executors.newSingleThreadExecutor { r ->
                Thread(r, "sk-diagnostics-io").apply { isDaemon = true }
            }
        val pending = java.util.concurrent.atomic.AtomicReference<Map<String, String>?>(null)
        val queued = java.util.concurrent.atomic.AtomicBoolean(false)
    }

    fun load(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        prefs.all.forEach { (key, value) ->
            if (key != "updated_at" && value != null) out[key] = value.toString()
        }
        val updated = prefs.getLong("updated_at", 0L)
        if (updated > 0L) {
            out["updated"] = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(updated))
        }
        return out
    }

    fun clear() {
        prefs.edit { clear() }
    }
}
