package com.skplayer.app

import com.skplayer.app.ui.AspectMode
import org.junit.Assert.assertEquals
import org.junit.Test

class AspectModeTest {

    @Test
    fun cycleOrderMatchesTheRequestedSequence() {
        assertEquals(AspectMode.CROP, AspectMode.FIT.next())
        assertEquals(AspectMode.FILL, AspectMode.CROP.next())
        assertEquals(AspectMode.ORIGINAL, AspectMode.FILL.next())
        assertEquals(AspectMode.FIT, AspectMode.ORIGINAL.next())
    }

    @Test
    fun fourTapsReturnToTheStartingMode() {
        var mode = AspectMode.FIT
        repeat(4) { mode = mode.next() }
        assertEquals(AspectMode.FIT, mode)
    }

    @Test
    fun eachTapMovesExactlyOneStep() {
        var mode = AspectMode.FIT
        mode = mode.next()
        assertEquals(AspectMode.CROP, mode)
        mode = mode.next()
        assertEquals(AspectMode.FILL, mode)
    }
}
