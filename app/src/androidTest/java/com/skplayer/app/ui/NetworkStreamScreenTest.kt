package com.skplayer.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * P4-072: Compose UI coverage for the network entry screen, the only screen
 * that turns free text into a playback request.
 *
 * Requires a connected device or emulator (`connectedDebugAndroidTest`).
 */
@RunWith(AndroidJUnit4::class)
class NetworkStreamScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun invalidSchemeShowsAClearErrorAndDoesNotStartPlayback() {
        var played: String? = null
        composeRule.setContent {
            NetworkStreamScreen(initialUrl = null, onPlay = { played = it }, onBack = {})
        }
        composeRule.onNodeWithText("https://example.com/video.mp4")
            .performTextInput("ftp://example.com/a.mp4")
        composeRule.onNodeWithText("Play stream").performClick()
        composeRule.onNodeWithText("Only http, https and rtsp links are supported.")
            .assertIsDisplayed()
        assertNull(played)
    }

    @Test
    fun validHttpsLinkStartsPlayback() {
        var played: String? = null
        composeRule.setContent {
            NetworkStreamScreen(initialUrl = null, onPlay = { played = it }, onBack = {})
        }
        composeRule.onNodeWithText("https://example.com/video.mp4")
            .performTextInput("https://cdn.example.com/a.m3u8")
        composeRule.onNodeWithText("Play stream").performClick()
        assertEquals("https://cdn.example.com/a.m3u8", played)
    }
}
