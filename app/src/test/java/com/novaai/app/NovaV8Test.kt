package com.novaai.app

import com.novaai.app.core.JoviMateDesign
import org.junit.Assert.*
import org.junit.Test

class NovaV8Test {

    @Test fun darkAmoledIsDefaultWhenNeverChosen() {
        // Belum pernah memilih tema -> gelap AMOLED bawaan.
        assertEquals(true, JoviMateDesign.darkModePref(
            hasDarkKey = false, darkValue = false, followSystem = false))
    }

    @Test fun explicitChoiceAlwaysWins() {
        assertEquals(false, JoviMateDesign.darkModePref(
            hasDarkKey = true, darkValue = false, followSystem = false))
        assertEquals(true, JoviMateDesign.darkModePref(
            hasDarkKey = true, darkValue = true, followSystem = true))
    }

    @Test fun followSystemOnlyWhenChosen() {
        assertNull(JoviMateDesign.darkModePref(
            hasDarkKey = false, darkValue = false, followSystem = true))
        assertTrue(JoviMateDesign.resolveDark(null, systemDark = true))
        assertFalse(JoviMateDesign.resolveDark(null, systemDark = false))
        assertTrue(JoviMateDesign.resolveDark(true, systemDark = false))
        assertFalse(JoviMateDesign.resolveDark(false, systemDark = true))
    }

    @Test fun designColorsMatchSpec() {
        assertEquals(0xFF050508L, JoviMateDesign.AMOLED_BACKGROUND)
        assertEquals(0xFF3B82F6L, JoviMateDesign.GLASS_BLUE)
        assertEquals(0xFF8B5CF6L, JoviMateDesign.GLASS_VIOLET)
    }
}
