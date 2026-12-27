package com.skplayer.app.playback

import java.nio.ByteBuffer

enum class StereoMode(val label: String) {
    ORIGINAL("Original"), MONO("Mono"), LEFT("Left to both"), RIGHT("Right to both"), SWAP("Swap channels");


    /** Operate on complete native PCM16 frames in the sink's own output, preserving its cursor. */
    fun mix(buffer: ByteBuffer, start: Int) {
        if (this == ORIGINAL) return
        var i = start
        while (i <= buffer.position() - 4) {
            val l = buffer.getShort(i)
            val r = buffer.getShort(i + 2)
            when (this) {
                LEFT -> buffer.putShort(i + 2, l)
                RIGHT -> buffer.putShort(i, r)
                SWAP -> buffer.putShort(i, r).putShort(i + 2, l)
                MONO -> {
                    val mean = ((l + r) / 2).toShort()
                    buffer.putShort(i, mean).putShort(i + 2, mean)
                }
                ORIGINAL -> return
            }
            i += 4
        }
    }
}
