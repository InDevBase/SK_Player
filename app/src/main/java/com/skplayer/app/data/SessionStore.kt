package com.skplayer.app.data

import android.content.Context
import androidx.core.content.edit

/**
 * Durable storage for the playback session. The record lives in app-private
 * preferences and is written on every checkpoint, so a force stop, crash or
 * process death still restores the exact position.
 *
 * The URI is stored because it is the only way to reopen the file; it is never
 * displayed, logged or written anywhere else.
 */
class SessionStore(context: Context) : SessionSink {

    private val prefs = context.applicationContext
        .getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun save(session: PlaybackSession?) = store(session?.encode())

    /** [SessionSink]: an already serialised record, or `null` to remove it. */
    override fun store(encoded: String?) {
        if (encoded == null) {
            prefs.edit { remove(KEY) }
        } else {
            prefs.edit { putString(KEY, encoded) }
        }
    }

    fun load(): PlaybackSession? = PlaybackSession.decode(prefs.getString(KEY, null))

    fun clear() = save(null)

    companion object {
        const val FILE = "sk_session"
        const val KEY = "session_v2"
    }
}
