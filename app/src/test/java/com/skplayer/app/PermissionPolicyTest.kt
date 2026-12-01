package com.skplayer.app

import android.Manifest
import org.junit.Assert.assertArrayEquals
import org.junit.Test

/** Storage-model permission matrix (P3-029/P3-030/P4-074). */
class PermissionPolicyTest {

    @Test
    fun android14AsksForPartialMediaAccessToo() {
        assertArrayEquals(
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            ),
            PermissionPolicy.required(34),
        )
        assertArrayEquals(
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            ),
            PermissionPolicy.required(35),
        )
    }

    @Test
    fun android13AsksOnlyForVideo() {
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_MEDIA_VIDEO),
            PermissionPolicy.required(33),
        )
    }

    @Test
    fun olderReleasesUseTheLegacyStoragePermission() {
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
            PermissionPolicy.required(32),
        )
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
            PermissionPolicy.required(26),
        )
    }
}
