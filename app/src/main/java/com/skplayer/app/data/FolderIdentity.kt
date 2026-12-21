package com.skplayer.app.data

import android.content.Context
import androidx.core.content.edit

/**
 * Stable folder identity (P3-003 / P3-004).
 *
 * The library used to identify folders by display name, so two different
 * folders called "Movies" merged, and renaming broke hidden-folder state.
 * MediaStore's BUCKET_ID is stable for the same directory, so it is the primary
 * key; the name is only a fallback for providers without an id.
 */
object FolderIdentity {

    const val UNCATEGORIZED_KEY = "uncategorized"

    /**
     * Stable folder key.
     *
     * Any non-null BUCKET_ID is used verbatim - including negative ids, which
     * some MediaStore providers return for real buckets (BUG15). Rejecting
     * negatives used to push those folders onto the display-name fallback where
     * same-name folders merged. Only a null id falls back to the name.
     */
    fun key(bucketId: Long?, bucketName: String?): String {
        if (bucketId != null) return "id:$bucketId"
        val name = bucketName?.trim().orEmpty()
        return if (name.isEmpty()) UNCATEGORIZED_KEY else "name:${name.lowercase()}"
    }

    fun key(video: VideoItem): String = key(video.bucketId, video.bucket)

    fun displayName(key: String, videos: List<VideoItem>): String {
        if (key == UNCATEGORIZED_KEY) return "Uncategorized"
        return videos.firstOrNull { key(it) == key }?.bucket
            ?.takeIf { it.isNotBlank() }
            ?: key.substringAfter(':').ifBlank { "Folder" }
    }

    /**
     * Migrates the legacy name-based hidden set to stable keys using the
     * currently scanned videos. Names that no longer exist are dropped (their
     * folders are gone anyway), which prevents stale hidden state.
     */
    fun migrateLegacyHidden(legacyNames: Set<String>, videos: List<VideoItem>): Set<String> =
        migrateLegacyNames(
            legacyNames,
            videos.map { it.bucketId to it.bucket },
        )

    /**
     * Pure-key form of [migrateLegacyHidden] so the migration policy is
     * testable without Android's MediaStore.
     */
    fun migrateLegacyNames(
        legacyNames: Set<String>,
        folders: List<Pair<Long?, String?>>,
    ): Set<String> {
        if (legacyNames.isEmpty()) return emptySet()
        val lowered = legacyNames.map { it.trim().lowercase() }.toSet()
        return folders.mapNotNull { (bucketId, name) ->
            val trimmed = name?.trim()
            if (trimmed != null && trimmed.lowercase() in lowered) key(bucketId, trimmed) else null
        }.toSet()
    }

    /** Videos that may be surfaced in lists and global search (P3-001 / P3-002). */
    fun visibleVideos(videos: List<VideoItem>, hiddenKeys: Set<String>): List<VideoItem> =
        if (hiddenKeys.isEmpty()) videos else videos.filter { key(it) !in hiddenKeys }

    fun hiddenKeysFor(videos: List<VideoItem>, hiddenKeys: Set<String>): Set<Long> =
        videos.filter { key(it) in hiddenKeys }.map { it.id }.toSet()
}

/** Persists hidden folders by stable key, migrating the old name-based set once. */
object HiddenFoldersStore {

    private const val PREFS = "skplayer_library"
    private const val KEYS = "hidden_folder_keys"
    private const val LEGACY_NAMES = "hidden_folders"

    /**
     * R01: a migration may only run after a real media scan, must never drop a
     * folder that is temporarily missing from a partial scan, and must not
     * clear the legacy names until every one of them has been resolved.
     */
    data class Migration(
        val keys: Set<String>,
        val migrated: Boolean,
        val clearLegacy: Boolean,
        val unresolved: Set<String>,
    )

    fun planMigration(
        stored: Set<String>?,
        legacyNames: Set<String>,
        scannedFolders: List<Pair<Long?, String?>>,
    ): Migration {
        val storedKeys = stored?.toSet().orEmpty()
        if (legacyNames.isEmpty()) {
            return Migration(storedKeys, migrated = false, clearLegacy = false, unresolved = emptySet())
        }
        if (scannedFolders.isEmpty()) {
            // Nothing scanned yet: keep whatever we already have, keep the legacy
            // names for a later successful scan, hide nothing new.
            return Migration(storedKeys, migrated = false, clearLegacy = false, unresolved = legacyNames)
        }

        val presentNames = scannedFolders.mapNotNull { it.second?.trim()?.lowercase() }.toSet()
        val resolvedNames = legacyNames.filter { it.trim().lowercase() in presentNames }.toSet()
        val unresolvedNames = legacyNames - resolvedNames
        val migratedKeys = FolderIdentity.migrateLegacyNames(resolvedNames, scannedFolders)

        return Migration(
            keys = storedKeys + migratedKeys,
            migrated = migratedKeys.isNotEmpty(),
            // Only clear the legacy set once nothing is left to resolve.
            clearLegacy = unresolvedNames.isEmpty(),
            unresolved = unresolvedNames,
        )
    }

    fun load(context: Context, videos: List<VideoItem>): Set<String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val plan = planMigration(
            stored = prefs.getStringSet(KEYS, null)?.toSet(),
            legacyNames = prefs.getStringSet(LEGACY_NAMES, null)?.toSet().orEmpty(),
            scannedFolders = videos.map { it.bucketId to it.bucket },
        )
        if (plan.migrated || plan.clearLegacy) {
            prefs.edit {
                putStringSet(KEYS, plan.keys)
                if (plan.clearLegacy) {
                    remove(LEGACY_NAMES)
                } else if (plan.unresolved.isNotEmpty()) {
                    // Keep only the names we could not resolve yet.
                    putStringSet(LEGACY_NAMES, plan.unresolved)
                }
            }
        }
        return plan.keys
    }

    fun save(context: Context, keys: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit { putStringSet(KEYS, keys) }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit {
                remove(KEYS)
                remove(LEGACY_NAMES)
            }
    }
}
