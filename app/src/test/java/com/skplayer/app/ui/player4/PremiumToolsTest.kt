package com.skplayer.app.ui.player4

import com.skplayer.app.playback.StereoMode
import org.junit.Assert.*
import org.junit.Test

class PremiumToolsTest {
    @Test fun videoSettingsRoundTrip() {
        val profile = VideoProfile(1.5f, AspectOption.R16_9, StereoMode.SWAP)
        assertEquals(profile, VideoProfile.decode(profile.encode()))
    }

    @Test fun invalidProfilesDoNotReachEngine() {
        listOf(null, "", "2|DEFAULT", "1|DEFAULT|missing", "NaN|DEFAULT|LEFT",
            "-1|DEFAULT|RIGHT", "3|DEFAULT|LEFT", "1|unknown|MONO").forEach {
            assertNull(VideoProfile.decode(it))
        }
    }

    @Test fun equalizerRejectsIncompatibleBandCountAndCorruption() {
        assertNull(decodeBands("0,20", 1, -100, 100))
        assertNull(decodeBands("0,oops", 2, -100, 100))
        assertNull(decodeBands(null, 1, -100, 100))
    }

    @Test fun equalizerClampsToCurrentDeviceLimits() {
        assertEquals(listOf<Short>(-100, 0, 100), decodeBands("-500,0,500", 3, -100, 100))
    }
}
