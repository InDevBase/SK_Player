package com.skplayer.app.playback

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class StereoModeTest {
    @Test fun frameMixPreservesPrefixAndCursor() {
        val expected = listOf(30000 to 20000, 25000 to 25000, 30000 to 30000, 20000 to 20000, 20000 to 30000)
        StereoMode.entries.forEachIndexed { i, mode ->
            val b = ByteBuffer.allocate(12).order(ByteOrder.nativeOrder())
                .putInt(17).putShort(30000).putShort(20000).putShort(-32768).putShort(-32768)
            mode.mix(b, 4)
            assertEquals(12, b.position())
            assertEquals(17, b.getInt(0))
            assertEquals(expected[i], b.getShort(4).toInt() to b.getShort(6).toInt())
            assertEquals(-32768, b.getShort(10).toInt())
        }
    }

    @Test fun oppositePeaksCancelAndPartialFrameStaysUntouched() {
        val b = ByteBuffer.allocateDirect(6).order(ByteOrder.nativeOrder())
            .putShort(-32768).putShort(32767).putShort(321)
        StereoMode.MONO.mix(b, 0)
        assertEquals(0, b.getInt(0))
        assertEquals(321, b.getShort(4).toInt())
        assertEquals(6, b.position())
    }
}
