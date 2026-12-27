package com.skplayer.app

import com.skplayer.app.ui.b2.*
import org.junit.Assert.assertEquals
import org.junit.Test

class PremiumPaletteTest {
    @Test fun freeAccountsRetainOriginalThemesAndFallBackAfterRevocation() {
        val free = setOf("b2", "emerald", "amber", "violet")
        B2Palettes.forEach {
            assertEquals(if (it.id in free) it.id else "b2", accessiblePalette(it.id, false).id)
            assertEquals(it.id, accessiblePalette(it.id, true).id)
        }
        assertEquals("b2", accessiblePalette("unknown", true).id)
    }
}
