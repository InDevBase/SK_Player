package com.skplayer.app.data

/**
 * One-time, non-destructive migration of the integrated 4.2 player's raw-URI resume store
 * (`sk_player_p4.xml`, keys `pos:<uri>` / `dur:<uri>`) into the unified, hashed
 * [PlaybackHistory] store (`sk_positions.xml`).
 *
 * Safety rules, as pure functions so they can be unit-tested without Android:
 * - Only positive numeric positions/durations are migrated.
 * - A URI that already has a unified position/duration is never overwritten; the existing
 *   unified entry is authoritative.
 * - Legacy keys are filtered here and removed by [PlaybackHistory] only after the unified
 *   values have been committed.
 * - Settings stored in `sk_player_p4.xml` (`resume`, offsets, etc.) are left untouched.
 */
object ResumeMigration {

    const val LEGACY_PREFS = "sk_player_p4"
    const val MIGRATED_FLAG = "resume_unified_v1"
    const val LEGACY_POS_PREFIX = "pos:"
    const val LEGACY_DUR_PREFIX = "dur:"
    const val LEGACY_HISTORY_KEY = "history"

    /**
     * `pos:<uri>` entries that are not yet durably present in the unified hashed store.
     * Keys listed in [unpersistedUnifiedKeys] (dirty in-memory entries from a prior failed
     * SharedPreferences `commit()`) are ignored so retries always rewrite them durably.
     */
    fun pendingPositions(
        legacyEntries: Map<String, *>,
        historyEntries: Map<String, *>,
        unpersistedUnifiedKeys: Set<String> = emptySet(),
    ): List<Pair<String, Long>> {
        val out = LinkedHashMap<String, Long>()
        legacyEntries.forEach { (key, raw) ->
            if (!key.startsWith(LEGACY_POS_PREFIX)) return@forEach
            val position = (raw as? Long) ?: return@forEach
            if (position <= 0L) return@forEach
            val uri = key.removePrefix(LEGACY_POS_PREFIX)
            if (uri.isBlank()) return@forEach
            val unifiedKey = HistoryKeys.key(uri)
            val existing = if (unifiedKey in unpersistedUnifiedKeys) 0L
            else (historyEntries[unifiedKey] as? Long) ?: 0L
            if (existing > 0L) return@forEach
            out.putIfAbsent(uri, position)
        }
        return out.entries.map { it.key to it.value }
    }

    /**
     * `dur:<uri>` entries that are not yet durably present in the unified hashed store.
     * Keys listed in [unpersistedUnifiedKeys] are ignored so retries always rewrite them durably.
     */
    fun pendingDurations(
        legacyEntries: Map<String, *>,
        historyEntries: Map<String, *>,
        unpersistedUnifiedKeys: Set<String> = emptySet(),
    ): List<Pair<String, Long>> {
        val out = LinkedHashMap<String, Long>()
        legacyEntries.forEach { (key, raw) ->
            if (!key.startsWith(LEGACY_DUR_PREFIX)) return@forEach
            val duration = (raw as? Long) ?: return@forEach
            if (duration <= 0L) return@forEach
            val uri = key.removePrefix(LEGACY_DUR_PREFIX)
            if (uri.isBlank()) return@forEach
            val unifiedDurKey = HistoryKeys.durationKey(uri)
            val existing = if (unifiedDurKey in unpersistedUnifiedKeys) 0L
            else (historyEntries[unifiedDurKey] as? Long) ?: 0L
            if (existing > 0L) return@forEach
            out.putIfAbsent(uri, duration)
        }
        return out.entries.map { it.key to it.value }
    }

    /** Raw-URI resume keys from the old 4.2 store that must be removed after migration. */
    fun legacyResumeKeys(legacyEntries: Map<String, *>): List<String> =
        legacyEntries.keys.filter {
            it.startsWith(LEGACY_POS_PREFIX) || it.startsWith(LEGACY_DUR_PREFIX)
        }

    /**
     * Commit-safe migration sequence: when pending records exist, [commitUnified] MUST return true
     * before [commitLegacyCleanup] is ever invoked. Returns true only when both the unified write
     * (if any) and the legacy cleanup commit succeeded, so a disk-full or I/O failure never deletes
     * the only surviving copy of a user's resume history.
     */
    fun runSafeMigration(
        hasPendingWrites: Boolean,
        commitUnified: () -> Boolean,
        commitLegacyCleanup: () -> Boolean,
    ): Boolean {
        if (hasPendingWrites && !commitUnified()) {
            return false
        }
        return commitLegacyCleanup()
    }
}
