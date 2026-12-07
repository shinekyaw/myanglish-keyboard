package com.myanglish.keyboard.ime

import com.myanglish.keyboard.prefs.KeyboardPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EmojiCatalogTest {

    @Test
    fun bundledCatalogAssetParsesCleanlyAndFollowsUts51VariantRules() {
        val assetFile = listOf(
            File("src/main/assets/emoji_catalog.tsv"),
            File("app/src/main/assets/emoji_catalog.tsv"),
        ).first { it.exists() }

        val items = assetFile.inputStream().use { EmojiCatalog.parseTsv(it) }
        assertTrue("Expected > 1500 base emojis, got ${items.size}", items.size > 1500)

        // All 9 canonical UTS #51 group indices should be present
        val groups = items.map { it.groupIndex }.toSet()
        assertEquals((0..8).toSet(), groups)

        // No duplicate base emojis
        assertEquals(items.size, items.map { it.base }.toSet().size)

        // Verify Myanmar cultural promotions sit at the front of their groups
        assertEquals("🇲🇲", items.first { it.groupIndex == EmojiCategoryTab.FLAGS.groupIndex }.base)
        assertEquals("🙏", items.first { it.groupIndex == EmojiCategoryTab.PEOPLE.groupIndex }.base)

        // Verify UTS #51 §2.7.1: Fitzpatrick skin tones drop preceding U+FE0F (e.g. ✌🏻 is 270C 1F3FB, NOT 270C FE0F 1F3FB)
        val victory = items.first { it.base == "✌️" }
        assertEquals(5, victory.skinVariants.size)
        assertEquals("\u270C\uD83C\uDFFB", victory.skinVariants.first())
        for (item in items) {
            for (variant in item.skinVariants) {
                assertFalse("Unexpected FE0F before Fitzpatrick tone in $variant", variant.contains("\uFE0F\uD83C\uDFFB"))
                assertFalse("Unexpected FE0F before Fitzpatrick tone in $variant", variant.contains("\uFE0F\uD83C\uDFFC"))
                assertFalse("Unexpected FE0F before Fitzpatrick tone in $variant", variant.contains("\uFE0F\uD83C\uDFFD"))
                assertFalse("Unexpected FE0F before Fitzpatrick tone in $variant", variant.contains("\uFE0F\uD83C\uDFFE"))
                assertFalse("Unexpected FE0F before Fitzpatrick tone in $variant", variant.contains("\uFE0F\uD83C\uDFFF"))
            }
        }
    }

    @Test
    fun offlineSearchMatchesEnglishBurmeseAndMyanglish() {
        val assetFile = listOf(
            File("src/main/assets/emoji_catalog.tsv"),
            File("app/src/main/assets/emoji_catalog.tsv"),
        ).first { it.exists() }
        val items = assetFile.inputStream().use { EmojiCatalog.parseTsv(it) }

        val lotusMatches = EmojiCatalog.search(items, "kyar")
        assertTrue(lotusMatches.any { it.base == "🪷" })

        val burmesePrayMatches = EmojiCatalog.search(items, "ဆုတောင်း")
        assertTrue(burmesePrayMatches.any { it.base == "🙏" })

        val englishHeartMatches = EmojiCatalog.search(items, "heart")
        assertTrue(englishHeartMatches.any { it.base == "❤️" })
    }

    @Test
    fun filterSupportedDropsUnsupportedBasesAndPartiallySupportedVariants() {
        val sample = listOf(
            EmojiItem(0, "😂", "joy", "joy"),
            EmojiItem(1, "🙏", "pray", "pray", listOf("🙏🏻", "🙏🏼", "🙏🏽", "🙏🏾", "🙏🏿")),
            EmojiItem(2, "🪷", "lotus", "lotus"),
        )
        val supported = EmojiCatalog.filterSupported(sample) { emoji ->
            // Simulate older Android API 29 where lotus (E14.0) is missing
            emoji != "🪷"
        }
        assertEquals(listOf("😂", "🙏"), supported.map { it.base })
        assertEquals(5, supported[1].skinVariants.size)
    }

    @Test
    fun recentsAndStickyVariantsPersistRoundTrip() {
        var recents = emptyList<String>()
        recents = KeyboardPrefs.updateRecentList(recents, "😂")
        recents = KeyboardPrefs.updateRecentList(recents, "🇲🇲")
        recents = KeyboardPrefs.updateRecentList(recents, "😂")
        assertEquals(listOf("😂", "🇲🇲"), recents)

        val encoded = KeyboardPrefs.encodeRecentEmojis(recents)
        assertEquals(recents, KeyboardPrefs.decodeRecentEmojis(encoded))

        val sticky = mapOf("🙏" to "🙏🏽", "✌️" to "✌🏻")
        val encodedSticky = KeyboardPrefs.encodeStickyVariants(sticky)
        assertEquals(sticky, KeyboardPrefs.decodeStickyVariants(encodedSticky))
    }

    @Test
    fun graphemeClusterLengthHandlesComplexSequencesAndText() {
        assertEquals(1, GraphemeUtils.fallbackLastClusterLength("abc"))
        assertEquals(4, GraphemeUtils.fallbackLastClusterLength("🇲🇲"))
        assertEquals(4, GraphemeUtils.fallbackLastClusterLength("🇺🇸🇲🇲"))
        assertEquals(2, GraphemeUtils.fallbackLastClusterLength("✌️"))
        assertEquals(3, GraphemeUtils.fallbackLastClusterLength("✌🏻"))
        assertEquals(5, GraphemeUtils.fallbackLastClusterLength("❤️‍🔥"))
        assertEquals(3, GraphemeUtils.fallbackLastClusterLength("1️⃣"))
        assertEquals(11, GraphemeUtils.fallbackLastClusterLength("👨‍👩‍👧‍👦"))
        assertEquals(14, GraphemeUtils.fallbackLastClusterLength("🏴󠁧󠁢󠁥󠁮󠁧󠁿"))
    }
}
