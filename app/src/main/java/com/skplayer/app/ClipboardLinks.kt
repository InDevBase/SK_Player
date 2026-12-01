package com.skplayer.app

import android.content.ClipboardManager
import android.content.Context

/**
 * Reads the clipboard only when a screen is opened or the user taps Paste Link.
 * There is intentionally no background polling.
 */
fun readClipboardLink(context: Context): String? = runCatching {
    val manager = context.getSystemService(ClipboardManager::class.java) ?: return@runCatching null
    val clip = manager.primaryClip ?: return@runCatching null
    if (clip.itemCount <= 0) return@runCatching null
    val text = clip.getItemAt(0).coerceToText(context)?.toString() ?: return@runCatching null
    StreamLinks.validate(text).url
}.getOrNull()
