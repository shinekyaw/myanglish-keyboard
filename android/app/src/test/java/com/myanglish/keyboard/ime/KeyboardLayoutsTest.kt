package com.myanglish.keyboard.ime

import com.myanglish.keyboard.prefs.InputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardLayoutsTest {

    @Test
    fun allThreeAlphaModesHaveMatchingFiveRowStructure() {
        val myanmar = KeyboardLayouts.buildRows(
            mode = InputMode.MYANMAR_DIRECT,
            layer = KeyboardLayer.ALPHA,
            burmeseDigitsInSymbols = false,
        )
        val english = KeyboardLayouts.buildRows(
            mode = InputMode.ENGLISH,
            layer = KeyboardLayer.ALPHA,
            burmeseDigitsInSymbols = false,
        )
        val myanglish = KeyboardLayouts.buildRows(
            mode = InputMode.MYANGLISH,
            layer = KeyboardLayer.ALPHA,
            burmeseDigitsInSymbols = false,
        )

        assertEquals(5, myanmar.size)
        assertEquals(5, english.size)
        assertEquals(5, myanglish.size)

        // English & Myanglish start with 1-0 number row, with clean Q-P letters below
        assertEquals(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), english[0].map { it.output })
        assertEquals(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), myanglish[0].map { it.output })
        assertNull(english[1][0].hint)
        assertNull(myanglish[1][0].hint)

        // Myanmar Direct uses the 4-row Gboard Burmese layout + bottom bar
        assertEquals(listOf("ဈ", "ဝ", "ဋ", "ုံ", "ော", "ဪ", "ရ", "ဂ", "ဟ", "၏"), myanmar[0].map { it.output })
        assertEquals(listOf("ဆ", "တ", "န", "မ", "အ", "ပ", "က", "င", "သ", "စ"), myanmar[1].map { it.output })
        assertEquals(listOf("ေ", "ျ", "ိ", "်", "ါ", "့", "ြ", "ု", "ူ", "း"), myanmar[2].map { it.output })
        assertEquals(listOf("⇧", "ဖ", "ထ", "ခ", "လ", "ဘ", "ည", "ာ", "ယ", "⌫"), myanmar[3].map { it.output })
        assertEquals(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), myanmar[0].map { it.hint })
        assertEquals(listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"), myanmar[1].map { it.hint })
        assertEquals("?၁၂၃", myanmar[4][0].label)
        assertTrue(myanmar[4][0].isPill)
        assertTrue(myanmar[4][5].isPill)
    }

    @Test
    fun combiningMarksDisplayWithDottedCircleWhileOutputStaysRaw() {
        val rows = KeyboardLayouts.buildRows(
            mode = InputMode.MYANMAR_DIRECT,
            layer = KeyboardLayer.ALPHA,
            burmeseDigitsInSymbols = false,
        )
        val row3 = rows[2]
        assertEquals("◌ေ", row3[0].label)
        assertEquals("ေ", row3[0].output)
        assertEquals("ဗ", row3[0].shiftLabel)
        assertEquals("ဗ", row3[0].shiftOutput)
        assertEquals("◌ျ", row3[1].label)
        assertEquals("◌ှ", row3[1].shiftLabel)
        assertEquals("ှ", row3[1].shiftOutput)

        val row1 = rows[0]
        assertEquals("◌ုံ", row1[3].label)
        assertEquals("ုံ", row1[3].output)
    }

    @Test
    fun commaKeyExposesLongPressEmojiAcrossAllModes() {
        for (mode in InputMode.entries) {
            val rows = KeyboardLayouts.buildRows(mode, KeyboardLayer.ALPHA, burmeseDigitsInSymbols = false)
            val bottom = rows.last()
            assertTrue("Expected comma/punctuation emoji long press in $mode", bottom.any { it.longPressOpensEmoji })
        }
    }
}
