package com.skplayer.app

import com.skplayer.app.data.FolderIdentity
import com.skplayer.app.data.LibraryFailureReason
import com.skplayer.app.data.LibraryFailures
import com.skplayer.app.data.LibraryScanException
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Regression tests for the reported 4.1 release blocker: "Download shows 2 videos, opening the
 * folder says 'Could not load videos'".
 *
 * The scan threw on optional MediaStore columns and the screen reported every failure as a
 * permission problem. These tests pin the parts verifiable on the JVM: folder grouping when
 * optional metadata is missing, and the failure classification the UI now uses.
 */
class LibraryAccessTest {

    // android.net.Uri is not available in JVM unit tests, so these cases exercise the pure
    // folder-identity overload instead of constructing VideoItem values.
    @Test
    fun aFolderWithNoBucketIdStillGroupsAndOpens() {
        // Download-style rows: the provider gave a bucket name but no BUCKET_ID.
        val keys = listOf(
            FolderIdentity.key(null, "Download"),
            FolderIdentity.key(null, "Download"),
        ).toSet()
        assertEquals("both rows must land in one folder", 1, keys.size)
        assertEquals("name:download", keys.first())
    }

    @Test
    fun rowsWithoutAnyBucketInformationGetTheirOwnFolderInsteadOfDisappearing() {
        val withName = FolderIdentity.key(42L, "Download")
        val withoutAnything = FolderIdentity.key(null, null)
        assertEquals("id:42", withName)
        assertEquals(FolderIdentity.UNCATEGORIZED_KEY, withoutAnything)
        assertEquals(2, setOf(withName, withoutAnything).size)
    }

    @Test
    fun aStableBucketIdWinsOverTheDisplayName() {
        // Two folders can share a name; BUCKET_ID keeps them apart.
        assertEquals("id:1", FolderIdentity.key(1L, "Camera"))
        assertEquals("id:2", FolderIdentity.key(2L, "Camera"))
        assertEquals("name:camera", FolderIdentity.key(null, "Camera").lowercase())
    }

    @Test
    fun aPermissionFailureIsReportedAsPermissionAndNothingElse() {
        assertEquals(
            LibraryFailureReason.PERMISSION,
            LibraryFailures.reasonFor(SecurityException("no read grant")),
        )
        assertEquals(
            LibraryFailureReason.PERMISSION,
            LibraryFailures.reasonFor(LibraryScanException(LibraryFailureReason.PERMISSION)),
        )
    }

    @Test
    fun aQueryFailureIsNotBlamedOnPermissions() {
        assertEquals(
            LibraryFailureReason.QUERY_FAILED,
            LibraryFailures.reasonFor(IllegalArgumentException("no column _ID")),
        )
        assertEquals(
            LibraryFailureReason.QUERY_FAILED,
            LibraryFailures.reasonFor(LibraryScanException(LibraryFailureReason.QUERY_FAILED)),
        )
    }

    @Test
    fun anUnavailableStoreIsItsOwnReason() {
        assertEquals(
            LibraryFailureReason.UNAVAILABLE,
            LibraryFailures.reasonFor(NullPointerException("provider returned no cursor")),
        )
        assertEquals(3, LibraryFailureReason.values().size)
    }
}
