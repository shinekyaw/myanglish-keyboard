package com.myanglish.keyboard.ime

/**
 * Deletes whole UTS #51 emoji sequences and Unicode grapheme clusters instead of splitting
 * surrogate pairs, variation selectors, Fitzpatrick modifiers, flags, or ZWJ ligatures.
 */
object GraphemeUtils {

    fun lastClusterLength(text: CharSequence): Int {
        if (text.isEmpty()) return 0
        try {
            val iter = android.icu.text.BreakIterator.getCharacterInstance()
            iter.setText(text)
            val prev = iter.preceding(text.length)
            if (prev != android.icu.text.BreakIterator.DONE && prev >= 0 && prev < text.length) {
                return text.length - prev
            }
        } catch (_: Throwable) {
            // Android ICU stubs throw RuntimeException under local JVM unit tests; fall through.
        }
        return fallbackLastClusterLength(text)
    }

    internal fun fallbackLastClusterLength(text: CharSequence): Int {
        if (text.isEmpty()) return 0
        val end = text.length
        var pos = end
        val lastCp = Character.codePointBefore(text, pos)
        pos -= Character.charCount(lastCp)

        // Regional indicator flags (paired ISO 3166-1 alpha-2 code points)
        if (isRegionalIndicator(lastCp)) {
            var riScan = pos
            var riCount = 1
            while (riScan > 0) {
                val prev = Character.codePointBefore(text, riScan)
                if (!isRegionalIndicator(prev)) break
                riScan -= Character.charCount(prev)
                riCount++
            }
            if (riCount % 2 == 0 && pos > 0) {
                val pairFirst = Character.codePointBefore(text, pos)
                pos -= Character.charCount(pairFirst)
            }
            return end - pos
        }

        // Subdivision flag tag sequences: U+1F3F4 [U+E0020..U+E007E]+ U+E007F
        if (lastCp == 0xE007F) {
            var scan = pos
            while (scan > 0) {
                val prev = Character.codePointBefore(text, scan)
                scan -= Character.charCount(prev)
                if (prev == 0x1F3F4) {
                    return end - scan
                }
                if (prev !in 0xE0020..0xE007E) break
            }
        }

        var needsPrecedingBase = isClusterExtender(lastCp)
        while (pos > 0) {
            if (needsPrecedingBase) {
                val prev = Character.codePointBefore(text, pos)
                pos -= Character.charCount(prev)
                needsPrecedingBase = isClusterExtender(prev)
            } else {
                val prev = Character.codePointBefore(text, pos)
                if (prev == 0x200D) {
                    pos -= Character.charCount(prev)
                    needsPrecedingBase = true
                } else {
                    break
                }
            }
        }
        return (end - pos).coerceAtLeast(1)
    }

    private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

    private fun isClusterExtender(cp: Int): Boolean =
        cp in 0xFE00..0xFE0F ||
            cp == 0x20E3 ||
            cp in 0x1F3FB..0x1F3FF ||
            cp in 0x1F9B0..0x1F9B3 ||
            cp == 0x200D ||
            isCombiningMark(cp)

    private fun isCombiningMark(cp: Int): Boolean {
        val type = Character.getType(cp)
        return type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt()
    }
}
