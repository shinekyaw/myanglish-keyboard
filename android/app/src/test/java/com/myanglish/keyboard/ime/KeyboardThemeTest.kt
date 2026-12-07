package com.myanglish.keyboard.ime

import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class KeyboardThemeTest {

    @Test
    fun fromStoredFallsBackToSystemOnUnknownValue() {
        assertEquals(KeyboardThemeId.SYSTEM, KeyboardThemeId.fromStored(null))
        assertEquals(KeyboardThemeId.SYSTEM, KeyboardThemeId.fromStored("NON_EXISTENT"))
        assertEquals(KeyboardThemeId.BAGAN_GOLD, KeyboardThemeId.fromStored("BAGAN_GOLD"))
        assertEquals(KeyboardThemeId.JADE, KeyboardThemeId.fromStored("JADE"))
    }

    @Test
    fun allNonSystemPresetsResolveDistinctPalettes() {
        assertNull(KeyboardPalette.resolvePreset(KeyboardThemeId.SYSTEM, true))
        val nonSystem = KeyboardThemeId.entries.filter { it != KeyboardThemeId.SYSTEM }
        assertEquals(6, nonSystem.size)
        val surfaces = nonSystem.map { id ->
            val p = KeyboardPalette.resolvePreset(id, true)
            assertNotNull(p)
            p!!.surface
        }.toSet()
        assertEquals(6, surfaces.size)
    }

    @Test
    fun borderlessModeMakesLetterAndFunctionalTransparentWhileKeepingSpaceAndPressVisible() {
        val bordered = KeyboardPalette.resolvePreset(KeyboardThemeId.JADE, showKeyBorders = true)!!
        assertEquals(bordered.keyBg, bordered.letterFill(false))
        assertEquals(bordered.keyFunctional, bordered.functionalFill(false))
        assertEquals(bordered.keyBg, bordered.spaceFill(false))

        val borderless = KeyboardPalette.resolvePreset(KeyboardThemeId.JADE, showKeyBorders = false)!!
        assertEquals(Color.TRANSPARENT, borderless.letterFill(false))
        assertEquals(Color.TRANSPARENT, borderless.functionalFill(false))
        assertEquals(borderless.keyPressed, borderless.letterFill(true))
        assertEquals(borderless.keyPressed, borderless.functionalFill(false, active = true))
        assertNotEquals(Color.TRANSPARENT, borderless.spaceFill(false))
        assertEquals(borderless.accent, borderless.accentFill(false))
    }
}
