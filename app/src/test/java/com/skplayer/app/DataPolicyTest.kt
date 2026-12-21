package com.skplayer.app

import com.skplayer.app.data.FolderIdentity
import com.skplayer.app.data.HiddenFoldersStore
import com.skplayer.app.data.PlaybackHistory
import com.skplayer.app.data.HistoryKeys
import com.skplayer.app.data.HistoryRetention
import com.skplayer.app.data.PlaybackSession
import com.skplayer.app.data.SessionItem
import com.skplayer.app.data.UriSafety
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Folder identity and history-key policy (P4-069, P4-070, P4-071). */
@Suppress("DEPRECATION")
class DataPolicyTest {

    @Test
    fun folderKeyPrefersMediaStoreBucketId() {
        assertEquals("id:42", FolderIdentity.key(42L, "Movies"))
        assertEquals("id:42", FolderIdentity.key(42L, "Renamed folder"))
    }

    // BUG15
    @Test
    fun negativeBucketIdsAreValidAndStayDistinct() {
        assertEquals("id:-1", FolderIdentity.key(-1L, "Movies"))
        assertEquals("id:-7", FolderIdentity.key(-7L, "Movies"))
        assertNotEquals(
            FolderIdentity.key(-7L, "Movies"),
            FolderIdentity.key(-8L, "Movies"),
        )
        // A negative id must not fall back to the shared display name.
        assertNotEquals(
            FolderIdentity.key(-7L, "Movies"),
            FolderIdentity.key(null, "Movies"),
        )
    }

    @Test
    fun zeroBucketIdIsStillAnIdentity() {
        assertEquals("id:0", FolderIdentity.key(0L, "Root"))
    }

    @Test
    fun sameDisplayNameWithDifferentIdsNeverCollides() {
        assertNotEquals(
            FolderIdentity.key(1L, "Movies"),
            FolderIdentity.key(2L, "Movies"),
        )
    }

    @Test
    fun folderKeyFallsBackToNameThenUncategorized() {
        assertEquals("name:movies", FolderIdentity.key(null, " Movies "))
        assertEquals(FolderIdentity.UNCATEGORIZED_KEY, FolderIdentity.key(null, null))
        assertEquals(FolderIdentity.UNCATEGORIZED_KEY, FolderIdentity.key(null, "   "))
    }

    @Test
    fun hiddenMigrationNeverRunsBeforeASuccessfulScan() {
        // BUG14: no folders scanned yet -> keep legacy state, migrate later.
        val pending = HiddenFoldersStore.planMigration(
            stored = null,
            legacyNames = setOf("Movies"),
            scannedFolders = emptyList(),
        )
        assertTrue(pending.keys.isEmpty())
        assertFalse(pending.migrated)
        assertFalse(pending.clearLegacy)
    }

    @Test
    fun hiddenMigrationRunsOnceAFolderIsKnown() {
        val done = HiddenFoldersStore.planMigration(
            stored = null,
            legacyNames = setOf("Movies"),
            scannedFolders = listOf(11L to "Movies", 12L to "Camera"),
        )
        assertEquals(setOf("id:11"), done.keys)
        assertTrue(done.migrated)
        assertTrue(done.clearLegacy)
    }

    @Test
    fun partialScanKeepsUnresolvedLegacyNamesAndExistingKeys() {
        // R01: "Camera" is not in this (partial) scan, so nothing may be lost.
        val plan = HiddenFoldersStore.planMigration(
            stored = setOf("id:99"),
            legacyNames = setOf("Movies", "Camera"),
            scannedFolders = listOf(11L to "Movies"),
        )
        assertEquals(setOf("id:99", "id:11"), plan.keys)
        assertTrue(plan.migrated)
        assertFalse(plan.clearLegacy)
        assertEquals(setOf("Camera"), plan.unresolved)
    }

    @Test
    fun storedKeysAlwaysWinOverLegacyNames() {
        val stored = HiddenFoldersStore.planMigration(
            stored = setOf("id:99"),
            legacyNames = setOf("Movies"),
            scannedFolders = listOf(11L to "Movies"),
        )
        // A non-empty scan resolves the legacy name and merges it with the
        // stored keys instead of replacing them.
        assertEquals(setOf("id:99", "id:11"), stored.keys)
        assertTrue(stored.migrated)
        assertTrue(stored.clearLegacy)
        assertTrue(stored.unresolved.isEmpty())
    }

    // BUG11
    @Test
    fun finishedVideosDoNotResumeIntoTheCredits() {
        assertFalse(PlaybackHistory.shouldResume(59_000L, 60_000L))
        assertFalse(PlaybackHistory.shouldResume(58_500L, 60_000L))
        assertTrue(PlaybackHistory.shouldResume(40_000L, 60_000L))
        assertTrue(PlaybackHistory.shouldResume(5_000L, 0L))
        assertFalse(PlaybackHistory.shouldResume(0L, 60_000L))
        assertEquals(0L, PlaybackHistory.resumeStartMs(59_500L, 60_000L))
        assertEquals(42_000L, PlaybackHistory.resumeStartMs(42_000L, 60_000L))
    }

    // Final gate (Task 1): diagnostic URLs lose the *whole* query and fragment,
    // so no parameter name list can ever be bypassed.
    @Test
    fun urlSanitisingDropsCredentialsAndWholeQuery() {
        val raw = "https://alice:s3cret@cdn.example.com/private/movie.mp4" +
            "?token=abc123&sig=deadbeef&quality=hd"
        val safe = UriSafety.sanitizeUrl(raw)
        assertFalse(safe.contains("alice"))
        assertFalse(safe.contains("s3cret"))
        assertFalse(safe.contains("abc123"))
        assertFalse(safe.contains("deadbeef"))
        assertFalse(safe.contains("quality"))
        assertEquals("https://cdn.example.com/private/movie.mp4?…", safe)
    }

    @Test
    fun signedCloudLinksLoseTheWholeQuery() {
        val safe = UriSafety.sanitizeUrl(
            "https://bucket.example.com/a.m3u8?X-Amz-Signature=feedface&X-Amz-Credential=AKIA"
        )
        assertFalse(safe.contains("feedface"))
        assertFalse(safe.contains("AKIA"))
        assertFalse(safe.contains("X-Amz"))
        assertEquals("https://bucket.example.com/a.m3u8?…", safe)
    }

    @Test
    fun errorMessagesNeverLeakTokensOrBearerValues() {
        val message = "HTTP 403 for https://cdn.example.com/v.mp4?access_token=zzz999 " +
            "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9"
        val safe = UriSafety.sanitize(message)
        assertFalse(safe.contains("zzz999"))
        assertFalse(safe.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertTrue(safe.contains("https://cdn.example.com/v.mp4?…"))
        assertTrue(safe.contains("Authorization: [redacted]"))
    }

    @Test
    fun httpAuthorizationHeadersAreRedacted() {
        val raw = "403 from https://h/a.mp4\nAuthorization: Basic abcdefghijklmnop"
        val safe = UriSafety.sanitize(raw)
        assertFalse(safe.contains("abcdefghijklmnop"))
        assertTrue(safe.contains("Authorization: [redacted]"))
    }

    @Test
    fun secretAssignmentsInProseAreRedacted() {
        val raw = "retry failed (password=topsecretvalue, api_key=EXAMPLEKEY123)"
        val safe = UriSafety.sanitize(raw)
        assertFalse(safe.contains("topsecretvalue"))
        assertFalse(safe.contains("EXAMPLEKEY123"))
        assertTrue(safe.contains("password= [redacted]"))
        assertTrue(safe.contains("api_key= [redacted]"))
    }

    @Test
    fun fragmentTokensAreRemovedEntirely() {
        val safe = UriSafety.sanitizeUrl("https://example.com/a.mp4#access_token=fragmentvalue")
        assertFalse(safe.contains("fragmentvalue"))
        assertFalse(safe.contains("access_token"))
        assertEquals("https://example.com/a.mp4#…", safe)
    }

    @Test
    fun credentialsWithoutASchemeAreRemoved() {
        assertEquals(
            "cdn.example.com/a.mp4",
            UriSafety.sanitizeUrl("alice:pwvalue@cdn.example.com/a.mp4"),
        )
    }

    @Test
    fun harmlessQueryValuesAreAlsoRemovedForDiagnostics() {
        assertEquals(
            "https://example.com/a.mp4?…",
            UriSafety.sanitizeUrl("https://example.com/a.mp4?quality=hd&lang=en"),
        )
    }

    @Test
    fun legacyNameBasedHiddenSetMigratesToStableKeys() {
        val migrated = FolderIdentity.migrateLegacyNames(
            legacyNames = setOf("Movies", "Nonexistent"),
            folders = listOf(
                11L to "Movies",
                12L to "Movies",
                13L to "Camera",
            ),
        )
        // Both folders that really are called "Movies" stay hidden, but they
        // remain separate entries instead of merging into one.
        assertEquals(setOf("id:11", "id:12"), migrated)
    }

    @Test
    fun emptyLegacySetMigratesToNothing() {
        assertTrue(FolderIdentity.migrateLegacyNames(emptySet(), listOf(1L to "A")).isEmpty())
    }

    @Test
    fun folderVisibilityFilterDropsHiddenKeys() {
        // Pure key-level equivalent of FolderIdentity.visibleVideos, which needs
        // a real MediaStore Uri for a VideoItem.
        val hidden = setOf(FolderIdentity.key(1L, "Movies"))
        val keys = listOf(
            FolderIdentity.key(1L, "Movies"),
            FolderIdentity.key(2L, "Camera"),
        )
        assertEquals(listOf(FolderIdentity.key(2L, "Camera")), keys.filter { it !in hidden })
    }

    @Test
    fun historyRetentionKeepsTheNewestRecords() {
        val timestamps = mapOf(
            "ht_a" to 100L,
            "ht_b" to 300L,
            "ht_c" to 200L,
            "ht_d" to 400L,
        )
        assertEquals(setOf("ht_a", "ht_c"), HistoryRetention.keysToPrune(timestamps, 2))
        assertTrue(HistoryRetention.keysToPrune(timestamps, 10).isEmpty())
        assertTrue(HistoryRetention.keysToPrune(emptyMap(), 1).isEmpty())
        assertTrue(HistoryRetention.keysToPrune(timestamps, -1).isEmpty())
    }

    @Test
    fun retentionPrunesThePairedPositionRecord() {
        assertEquals("h_abc", HistoryRetention.positionKeyFor("ht_abc"))
        assertEquals("h_x", HistoryRetention.positionKeyFor("h_x"))
    }

    // R07 / final gate: durable playback session serialisation.
    @Test
    fun playbackSessionRoundTrips() {
        val session = PlaybackSession(
            items = listOf(SessionItem(9L, "Clip.mp4", "content://media/external/video/media/9")),
            index = 0,
            positionMs = 30_000L,
            playing = true,
            speed = 1.5f,
        )
        assertEquals(session, PlaybackSession.decode(session.encode()))
    }

    @Test
    fun historyKeysAreHashedAndNeverContainTheUri() {
        val uri = "https://user:secret@example.com/private/movie.mp4?token=abc123"
        val key = HistoryKeys.key(uri)
        assertTrue(key.startsWith(HistoryKeys.PREFIX))
        assertFalse(key.contains("example.com"))
        assertFalse(key.contains("secret"))
        assertFalse(key.contains("abc123"))
        assertEquals(key, HistoryKeys.key(uri))
        assertNotEquals(key, HistoryKeys.key(uri + "2"))
    }

    @Test
    @Suppress("DEPRECATION") // Explicitly asserts that legacy keys are rejected.
    fun historyTimestampsHaveTheirOwnNamespace() {
        val uri = "content://media/external/video/media/7"
        assertTrue(HistoryKeys.timestampKey(uri).startsWith("ht_"))
        assertNotEquals(HistoryKeys.key(uri), HistoryKeys.timestampKey(uri))
        assertTrue(HistoryKeys.isSafeKey(HistoryKeys.key(uri)))
        assertTrue(HistoryKeys.isSafeKey(HistoryKeys.timestampKey(uri)))
        assertFalse(HistoryKeys.isSafeKey(HistoryKeys.legacyPositionKey(uri)))
    }

    @Test
    fun errorMessagesDropEmbeddedCredentials() {
        val message = "Source error: https://admin:hunter2@cdn.example.com/a.m3u8 failed"
        val safe = UriSafety.sanitize(message)
        assertFalse(safe.contains("hunter2"))
        assertFalse(safe.contains("admin"))
        assertTrue(safe.contains("cdn.example.com"))
    }

    @Test
    fun sanitizeLeavesPlainTextAlone() {
        assertEquals("Playback failed", UriSafety.sanitize("Playback failed"))
    }

    // ---- release gate: adversarial diagnostic sanitising -----------------

    @Test
    fun encodedQueryIntroducerCannotHideParameters() {
        val safe = UriSafety.sanitizeUrl(
            "https://cdn.example.com/a.mp4%3Ftoken%3Dsecretvalue%26sig%3Ddeadbeef",
        )
        assertFalse(safe.contains("secretvalue"))
        assertFalse(safe.contains("deadbeef"))
        assertFalse(safe.lowercase().contains("token"))
        assertEquals("https://cdn.example.com/a.mp4?…", safe)
    }

    @Test
    fun encodedFragmentIntroducerCannotHideTokens() {
        val safe = UriSafety.sanitizeUrl("https://h.example/a.mp4%23access_token%3Dfragvalue")
        assertFalse(safe.contains("fragvalue"))
        assertFalse(safe.contains("access_token"))
        assertEquals("https://h.example/a.mp4#…", safe)
    }

    @Test
    fun matrixSessionParametersAreRemoved() {
        val safe = UriSafety.sanitizeUrl("https://h.example/watch/a.mp4;jsessionid=deadbeef99")
        assertFalse(safe.contains("deadbeef99"))
        assertFalse(safe.contains("jsessionid"))
        assertEquals("https://h.example/watch/a.mp4", safe)
    }

    @Test
    fun unknownVendorParameterNamesAreRemovedWithTheWholeQuery() {
        // No vocabulary contains `hdnts` or `_sg`; the query is dropped anyway.
        val safe = UriSafety.sanitizeUrl(
            "https://edge.example.com/live/a.m3u8?hdnts=exp=1700000000~acl=%2F*~hmac=abc123def",
        )
        assertFalse(safe.contains("abc123def"))
        assertFalse(safe.contains("hmac"))
        assertFalse(safe.contains("hdnts"))
        assertEquals("https://edge.example.com/live/a.m3u8?…", safe)
    }

    @Test
    fun schemeLessLinkInProseLosesItsQuery() {
        val safe = UriSafety.sanitize("download failed cdn.example.com/a.mp4?hdnts=exp=1~hmac=zzz999")
        assertFalse(safe.contains("zzz999"))
        assertFalse(safe.contains("hdnts"))
        assertTrue(safe.contains("cdn.example.com/a.mp4?…"))
    }

    @Test
    fun unknownVendorHeaderNamesAreRedactedByShape() {
        val safe = UriSafety.sanitize(
            "request failed\nX-Subsonic-Token: abcdef123456\nX-Vendor-Hash: 998877deadbeef",
        )
        assertFalse(safe.contains("abcdef123456"))
        assertFalse(safe.contains("998877deadbeef"))
        assertTrue(safe.contains("X-Subsonic-Token: [redacted]"))
        assertTrue(safe.contains("X-Vendor-Hash: [redacted]"))
    }

    @Test
    fun opaqueValueWithAnUnknownNameIsStillRedacted() {
        val safe = UriSafety.sanitize("cfg extra=Zm9vYmFyYmF6cXV1eDEyMzQ1Ng sent")
        assertFalse(safe.contains("Zm9vYmFyYmF6cXV1eDEyMzQ1Ng"))
        assertTrue(safe.contains("extra=[redacted]"))
    }

    @Test
    fun jwtIsRedactedEvenWithoutTheBearerPrefix() {
        val token = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dozjgNryP4J3jVmNHl0w5N"
        val safe = UriSafety.sanitize("expired $token for the user")
        assertFalse(safe.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(safe.contains("dozjgNryP4J3jVmNHl0w5N"))
    }

    @Test
    fun credentialsInTheMiddleOfTextAreRemoved() {
        val safe = UriSafety.sanitize("source alice:pwvalue@cdn.example.com/a.mp4 failed")
        assertFalse(safe.contains("alice"))
        assertFalse(safe.contains("pwvalue"))
        assertTrue(safe.contains("cdn.example.com/a.mp4"))
    }

    @Test
    fun sanitisingIsIdempotentForEverySecretShape() {
        val corpus = listOf(
            "https://alice:pw@h/a.mp4?token=abc#frag",
            "https://h/a.mp4%3Ftoken%3Dabc",
            "https://h/a.mp4;jsessionid=deadbeef",
            "cdn.example.com/a.mp4?hdnts=exp=1~hmac=zzz",
            "403 from https://h/a.mp4\nAuthorization: Basic abcdefghijkl",
            "X-Vendor-Hash: 998877deadbeef",
            "cfg extra=Zm9vYmFyYmF6cXV1eDEyMzQ1Ng",
            "retry (password=topsecret, api_key=EXAMPLEKEY123)",
            "Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.abcdefgh",
            "plain text with no secrets",
        )
        corpus.forEach { input ->
            val once = UriSafety.sanitize(input)
            assertEquals("not idempotent for: $input", once, UriSafety.sanitize(once))
        }
        listOf(
            "https://alice:pw@h/a.mp4?token=abc#frag",
            "https://h/a.mp4%3Ftoken%3Dabc",
            "https://h/a.mp4;js=1",
            "alice:pw@h.example/a.mp4",
        ).forEach { input ->
            val once = UriSafety.sanitizeUrl(input)
            assertEquals("url not idempotent for: $input", once, UriSafety.sanitizeUrl(once))
        }
    }

    @Test
    fun sanitizingNeverThrowsAndNeverKeepsTheSecretOnMalformedInput() {
        val inputs = listOf(
            "", " ", "?", "#", "://", "http://", "http://?token=leak1",
            "%%%", "a:b@c", "user@", "https://[::1]:8443/a?b#c",
            "\u0000\u001F token=leak2", "https://", "https://?token=leak3#x",
            "….mp4?token=leak4",
        )
        inputs.forEach { input ->
            val safe = UriSafety.sanitize(input)
            assertFalse("leak in: $input", safe.contains("leak1"))
            assertFalse("leak in: $input", safe.contains("leak2"))
            assertFalse("leak in: $input", safe.contains("leak3"))
            assertFalse("leak in: $input", safe.contains("leak4"))
            UriSafety.sanitizeUrl(input)
        }
    }

    @Test
    fun diagnosticsKeepHostAndPathSoTheUserKnowsWhichFileFailed() {
        assertEquals(
            "https://cdn.example.com/movies/holiday.mp4?…",
            UriSafety.sanitizeUrl("https://cdn.example.com/movies/holiday.mp4?token=a#b"),
        )
        assertEquals(
            "https://cdn.example.com:8443/a/b.m3u8?…",
            UriSafety.sanitizeUrl("https://cdn.example.com:8443/a/b.m3u8?X-Sig=1"),
        )
    }

    // S-14: the durable playback session holds a raw video URI, so it must be
    // excluded from cloud backup and device transfer like the resume history.
    @Test
    fun durableSessionStoreIsExcludedFromBackupAndTransfer() {
        val files = listOf(
            "src/main/res/xml/backup_rules.xml",
            "app/src/main/res/xml/backup_rules.xml",
        )
        val backup = files.map { path: String -> java.io.File(path) }.firstOrNull { it.isFile }
        assertTrue("backup_rules.xml must be present", backup != null)
        val backupText = backup!!.readText()
        assertTrue(backupText.contains("sk_session.xml"))
        assertTrue(backupText.contains("sk_positions.xml"))

        val rules = files.map { it.replace("backup_rules", "data_extraction_rules") }
            .map { path: String -> java.io.File(path) }.firstOrNull { it.isFile }
        assertTrue("data_extraction_rules.xml must be present", rules != null)
        val rulesText = rules!!.readText()
        // One exclusion in cloud-backup and one in device-transfer.
        assertEquals(2, Regex("sk_session\\.xml").findAll(rulesText).count())
        assertEquals(2, Regex("sk_positions\\.xml").findAll(rulesText).count())
    }

    @Test
    fun secretAssignmentInsideThePathIsRedactedNotCutAway() {
        val safe = UriSafety.sanitizeUrl("https://h.example/dl/token=abc123/movie.mp4")
        assertFalse(safe.contains("abc123"))
        assertEquals("https://h.example/dl/token=[redacted]/movie.mp4", safe)
        // The retained part still identifies the request for the user.
        assertTrue(safe.contains("movie.mp4"))
    }

    // ---- issue #5: untrusted UI labels -----------------------------------

    @Test
    fun anUntrustedLabelLosesEverySecretShape() {
        assertEquals(
            "Holiday video",
            UriSafety.safeLabel("Holiday video", "Video"),
        )
        // A display name that is really a signed URL.
        val urlLabel = UriSafety.safeLabel(
            "https://cdn.example.com/a.mp4?token=abc123&sig=deadbeef",
            "Video",
        )
        assertFalse(urlLabel.contains("abc123"))
        assertFalse(urlLabel.contains("deadbeef"))
        assertTrue(urlLabel.contains("cdn.example.com/a.mp4"))

        // A header-looking label, a JWT and a secret assignment.
        assertFalse(UriSafety.safeLabel("Authorization: Bearer abcdef123456", "Video").contains("abcdef123456"))
        assertFalse(UriSafety.safeLabel("eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.abcdefgh", "Video").contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(UriSafety.safeLabel("clip access_token=zzz999", "Video").contains("zzz999"))
    }

    @Test
    fun aBlankOrOverlongLabelFallsBackOrTruncates() {
        assertEquals("Video", UriSafety.safeLabel(null, "Video"))
        assertEquals("Video", UriSafety.safeLabel("   ", "Video"))
        val long = "x".repeat(400)
        val safe = UriSafety.safeLabel(long, "Video")
        assertEquals(121, safe.length)
        assertTrue(safe.endsWith("…"))
    }

    @Test
    fun safeLabelIsIdempotentForTheUi() {
        val once = UriSafety.safeLabel("https://h/a.mp4?token=abc", "Video")
        assertEquals(once, UriSafety.safeLabel(once, "Video"))
    }
}
