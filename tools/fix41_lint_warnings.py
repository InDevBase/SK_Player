#!/usr/bin/env python3
"""Resolve the remaining lint warnings without weakening anything.

Two warnings only:
  * UseKtx (34) - `prefs.edit().putX(...).apply()` becomes `prefs.edit { putX(...) }`,
    and `Uri.parse(x)` becomes `x.toUri()`. Both are behaviour-identical: the KTX
    `edit {}` commits with `apply()` by default, exactly like the old chain.
  * ImplicitSamInstance (1) - `ctx.stopService(Intent(...))` where the Intent is built
    inline. The detector is reading `PlaybackService::class.java` as an implicit SAM
    conversion; naming the Intent first removes the ambiguity and the warning.
"""

from __future__ import annotations

import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

EDIT_SITES = {
    "app/src/main/java/com/skplayer/app/playback/PlaybackQueueManager.kt": [
        (
            """        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, PlaylistQueuePolicy.encode(state))
            .apply()""",
            """        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY, PlaylistQueuePolicy.encode(state))
        }""",
        )
    ],
    "app/src/main/java/com/skplayer/app/playback/SubtitleStyling.kt": [
        (
            """        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putFloat(KEY_SIZE, style.textSizeSp)
            .putInt(KEY_COLOR, style.textColor)
            .putBoolean(KEY_BOLD, style.bold)
            .putBoolean(KEY_BACKGROUND, style.backgroundEnabled)
            .putFloat(KEY_BOTTOM, style.bottomFraction)
            .putBoolean(KEY_EMBEDDED, style.useEmbeddedStyle)
            .apply()""",
            """        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putFloat(KEY_SIZE, style.textSizeSp)
            putInt(KEY_COLOR, style.textColor)
            putBoolean(KEY_BOLD, style.bold)
            putBoolean(KEY_BACKGROUND, style.backgroundEnabled)
            putFloat(KEY_BOTTOM, style.bottomFraction)
            putBoolean(KEY_EMBEDDED, style.useEmbeddedStyle)
        }""",
        )
    ],
    "app/src/main/java/com/skplayer/app/playback/PlatformEqualizer.kt": [
        (
            """        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, state.enabled)
            .putString(KEY_PRESET, state.presetName)
            .putString(KEY_GAINS, state.gainsDb.joinToString(","))
            .apply()""",
            """        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_ENABLED, state.enabled)
            putString(KEY_PRESET, state.presetName)
            putString(KEY_GAINS, state.gainsDb.joinToString(","))
        }""",
        )
    ],
    "app/src/main/java/com/skplayer/app/playback/BackgroundPlayback.kt": [
        (
            """        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()""",
            """        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_ENABLED, enabled)
        }""",
        )
    ],
    "app/src/main/java/com/skplayer/app/ui/LibrarySort.kt": [
        (
            """    context.getSharedPreferences(SORT_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(SORT_KEY, sort.name)
        .apply()""",
            """    context.getSharedPreferences(SORT_PREFS, Context.MODE_PRIVATE).edit {
        putString(SORT_KEY, sort.name)
    }""",
        )
    ],
    "app/src/main/java/com/skplayer/app/ui/AspectMode.kt": [
        (
            """    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_ASPECT, mode.name)
        .apply()""",
            """    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
        putString(KEY_ASPECT, mode.name)
    }""",
        ),
        (
            """    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_ORIENTATION, mode.name)
        .apply()""",
            """    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
        putString(KEY_ORIENTATION, mode.name)
    }""",
        ),
    ],
    "app/src/main/java/com/skplayer/app/data/SessionStore.kt": [
        (
            "            prefs.edit().remove(KEY).apply()",
            "            prefs.edit { remove(KEY) }",
        ),
        (
            "            prefs.edit().putString(KEY, encoded).apply()",
            "            prefs.edit { putString(KEY, encoded) }",
        ),
    ],
    "app/src/main/java/com/skplayer/app/data/PlaybackHistory.kt": [
        (
            """        prefs(context).edit()
            .putLong(HistoryKeys.key(uriString), positionMs)
            .putLong(HistoryKeys.timestampKey(uriString), System.currentTimeMillis())
            .remove(HistoryKeys.legacyPositionKey(uriString))
            .remove(HistoryKeys.legacyTimestampKey(uriString))
            .apply()""",
            """        prefs(context).edit {
            putLong(HistoryKeys.key(uriString), positionMs)
            putLong(HistoryKeys.timestampKey(uriString), System.currentTimeMillis())
            remove(HistoryKeys.legacyPositionKey(uriString))
            remove(HistoryKeys.legacyTimestampKey(uriString))
        }""",
        ),
        (
            """        p.edit()
            .putLong(key, legacy)
            .putLong(HistoryKeys.timestampKey(uriString), stamp)
            .remove(HistoryKeys.legacyPositionKey(uriString))
            .remove(HistoryKeys.legacyTimestampKey(uriString))
            .apply()""",
            """        p.edit {
            putLong(key, legacy)
            putLong(HistoryKeys.timestampKey(uriString), stamp)
            remove(HistoryKeys.legacyPositionKey(uriString))
            remove(HistoryKeys.legacyTimestampKey(uriString))
        }""",
        ),
        (
            """        prefs(context).edit()
            .remove(HistoryKeys.key(uriString))
            .remove(HistoryKeys.timestampKey(uriString))
            .remove(HistoryKeys.legacyPositionKey(uriString))
            .remove(HistoryKeys.legacyTimestampKey(uriString))
            .apply()""",
            """        prefs(context).edit {
            remove(HistoryKeys.key(uriString))
            remove(HistoryKeys.timestampKey(uriString))
            remove(HistoryKeys.legacyPositionKey(uriString))
            remove(HistoryKeys.legacyTimestampKey(uriString))
        }""",
        ),
        (
            """        val editor = preferences.edit()
        stale.forEach { timestampKey ->
            editor.remove(timestampKey)
            editor.remove(HistoryRetention.positionKeyFor(timestampKey))
        }
        editor.apply()""",
            """        preferences.edit {
            stale.forEach { timestampKey ->
                remove(timestampKey)
                remove(HistoryRetention.positionKeyFor(timestampKey))
            }
        }""",
        ),
        (
            "        prefs(context).edit().clear().apply()",
            "        prefs(context).edit { clear() }",
        ),
    ],
    "app/src/main/java/com/skplayer/app/data/FolderIdentity.kt": [
        (
            """        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEYS, keys)
            .apply()""",
            """        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putStringSet(KEYS, keys)
        }""",
        ),
        (
            """        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEYS)
            .remove(LEGACY_NAMES)
            .apply()""",
            """        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            remove(KEYS)
            remove(LEGACY_NAMES)
        }""",
        ),
        (
            """            val editor = prefs.edit().putStringSet(KEYS, plan.keys)
            if (plan.clearLegacy) {
                editor.remove(LEGACY_NAMES)
            } else if (plan.unresolved.isNotEmpty()) {
                // Keep only the names we could not resolve yet.
                editor.putStringSet(LEGACY_NAMES, plan.unresolved)
            }
            editor.apply()""",
            """            prefs.edit {
                putStringSet(KEYS, plan.keys)
                if (plan.clearLegacy) {
                    remove(LEGACY_NAMES)
                } else if (plan.unresolved.isNotEmpty()) {
                    // Keep only the names we could not resolve yet.
                    putStringSet(LEGACY_NAMES, plan.unresolved)
                }
            }""",
        ),
    ],
    "app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt": [
        (
            """            context.getSharedPreferences("sk_player_sync", Context.MODE_PRIVATE).edit()
                .putLong(SyncOffsetPolicy.key(uriKey, SyncTarget.AUDIO), offset.offsetMs)
                .apply()""",
            """            context.getSharedPreferences("sk_player_sync", Context.MODE_PRIVATE).edit {
                putLong(SyncOffsetPolicy.key(uriKey, SyncTarget.AUDIO), offset.offsetMs)
            }""",
        ),
        (
            """            context.getSharedPreferences("sk_player_sync", Context.MODE_PRIVATE).edit()
                .putLong(SyncOffsetPolicy.key(uriKey, SyncTarget.SUBTITLE), offset.offsetMs)
                .apply()""",
            """            context.getSharedPreferences("sk_player_sync", Context.MODE_PRIVATE).edit {
                putLong(SyncOffsetPolicy.key(uriKey, SyncTarget.SUBTITLE), offset.offsetMs)
            }""",
        ),
        (
            """        val store = abPrefs().edit()
        val key = AbRepeatKeys.forMedia(uriNow.toString())
        if (state.isActive) store.putString(key, AbRepeatKeys.encode(state)) else store.remove(key)
        store.apply()""",
            """        val key = AbRepeatKeys.forMedia(uriNow.toString())
        val encoded = if (state.isActive) AbRepeatKeys.encode(state) else null
        abPrefs().edit {
            if (encoded != null) putString(key, encoded) else remove(key)
        }""",
        ),
        (
            "        mutableStateOf(restoreSubtitleUri?.let { runCatching { Uri.parse(it) }.getOrNull() })",
            "        mutableStateOf(restoreSubtitleUri?.let { runCatching { it.toUri() }.getOrNull() })",
        ),
        (
            "        val externalSubtitle = snapshot.subtitleUri?.let { Uri.parse(it) }",
            "        val externalSubtitle = snapshot.subtitleUri?.let { it.toUri() }",
        ),
    ],
    "app/src/main/java/com/skplayer/app/playback/MediaItems.kt": [
        ("        val uri = Uri.parse(request.uri)", "        val uri = request.uri.toUri()"),
        (
            "                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle))",
            "                    MediaItem.SubtitleConfiguration.Builder(subtitle.toUri())",
        ),
    ],
    "app/src/main/java/com/skplayer/app/playback/ThumbnailExtractor.kt": [
        (
            "            MediaMetadataRetriever().apply { setDataSource(context, android.net.Uri.parse(source)) }",
            "            MediaMetadataRetriever().apply { setDataSource(context, source.toUri()) }",
        )
    ],
    "app/src/main/java/com/skplayer/app/data/UriSafety.kt": [
        ("        val parsed = Uri.parse(raw)", "        val parsed = raw.toUri()"),
    ],
    "app/src/main/java/com/skplayer/app/MainActivity.kt": [
        (
            "            state.getString(STATE_EXTERNAL)?.let { externalUri = Uri.parse(it) }",
            "            state.getString(STATE_EXTERNAL)?.let { externalUri = it.toUri() }",
        ),
        (
            "            state.getString(STATE_PICKED)?.let { pickedUri = Uri.parse(it) }",
            "            state.getString(STATE_PICKED)?.let { pickedUri = it.toUri() }",
        ),
        ("                        uri = Uri.parse(stream),", "                        uri = stream.toUri(),"),
        (
            "        val uri = runCatching { Uri.parse(uriString) }.getOrNull()",
            "        val uri = runCatching { uriString.toUri() }.getOrNull()",
        ),
        ("    val parsed = Uri.parse(url)", "    val parsed = url.toUri()"),
        ("    uri = Uri.parse(uri),", "    uri = uri.toUri(),"),
    ],
}

STOP_SERVICE_SITE = (
    "app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt",
    "                runCatching { ctx.stopService(Intent(ctx, PlaybackService::class.java)) }",
    "                val stopIntent = Intent(ctx, PlaybackService::class.java)\n"
    "                runCatching { ctx.stopService(stopIntent) }",
)


def add_import(text: str, import_line: str) -> str:
    if import_line in text:
        return text
    lines = text.split("\n")
    # Insert after the last existing androidx.core import, else after the last import.
    last_core = max((i for i, l in enumerate(lines) if l.startswith("import androidx.core.")), default=-1)
    if last_core >= 0:
        lines.insert(last_core + 1, import_line)
    else:
        last_import = max(i for i, l in enumerate(lines) if l.startswith("import "))
        lines.insert(last_import + 1, import_line)
    return "\n".join(lines)


def main() -> int:
    for rel, sites in EDIT_SITES.items():
        path = os.path.join(ROOT, rel)
        text = open(path, encoding="utf-8").read()
        original = text
        for old, new in sites:
            if old == new:
                continue
            if old not in text:
                print(f"MISS {rel}: {old.strip().splitlines()[0][:70]}")
                continue
            text = text.replace(old, new, 1)
        if "\.edit {" in text or ".edit {" in text:
            text = add_import(text, "import androidx.core.content.edit")
        if ".toUri()" in text:
            text = add_import(text, "import androidx.core.net.toUri")
        if text != original:
            open(path, "w", encoding="utf-8").write(text)
            print(f"patched {rel}")

    rel, old, new = STOP_SERVICE_SITE
    path = os.path.join(ROOT, rel)
    text = open(path, encoding="utf-8").read()
    if old in text:
        text = text.replace(old, new, 1)
        open(path, "w", encoding="utf-8").write(text)
        print(f"patched stopService in {rel}")
    else:
        print("MISS stopService site")

    # Drop imports that are now unused.
    for rel in EDIT_SITES:
        path = os.path.join(ROOT, rel)
        text = open(path, encoding="utf-8").read()
        body = "\n".join(l for l in text.split("\n") if not l.startswith("import "))
        changed = False
        for symbol, line in (
            ("Uri", "import android.net.Uri"),
            ("android.net.Uri", "import android.net.Uri"),
        ):
            if line in text and not re.search(r"\bUri\s*[.(]", body):
                text = text.replace(line + "\n", "")
                changed = True
        if changed:
            open(path, "w", encoding="utf-8").write(text)
            print(f"dropped unused android.net.Uri from {rel}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
