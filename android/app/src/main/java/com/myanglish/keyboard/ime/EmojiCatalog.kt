package com.myanglish.keyboard.ime

import android.content.Context
import android.graphics.Paint
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.graphics.PaintCompat
import com.myanglish.keyboard.R
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.util.concurrent.Executors

enum class EmojiCategoryTab(
    val groupIndex: Int,
    val title: String,
    val iconRes: Int,
) {
    RECENTS(-1, "Recents", R.drawable.ic_emoji_tab_recents),
    SMILEYS(0, "Smileys & Emotion", R.drawable.ic_toolbar_emoji),
    PEOPLE(1, "People & Body", R.drawable.ic_emoji_tab_people),
    ANIMALS(2, "Animals & Nature", R.drawable.ic_emoji_tab_animals),
    FOOD(3, "Food & Drink", R.drawable.ic_emoji_tab_food),
    TRAVEL(4, "Travel & Places", R.drawable.ic_emoji_tab_travel),
    ACTIVITIES(5, "Activities", R.drawable.ic_emoji_tab_activities),
    OBJECTS(6, "Objects", R.drawable.ic_emoji_tab_objects),
    SYMBOLS(7, "Symbols", R.drawable.ic_emoji_tab_symbols),
    FLAGS(8, "Flags", R.drawable.ic_emoji_tab_flags),
}

data class EmojiItem(
    val groupIndex: Int,
    val base: String,
    val name: String,
    val searchText: String,
    val skinVariants: List<String> = emptyList(),
)

/**
 * Loads the Unicode 16.0 UTS #51 offline emoji catalog from assets/emoji_catalog.tsv, filters every
 * entry and Fitzpatrick skin-tone sequence through PaintCompat.hasGlyph() off the UI thread, and
 * caches the verified device-compatible list in device-protected cache storage.
 */
object EmojiCatalog {

    private const val ASSET_NAME = "emoji_catalog.tsv"
    private const val CACHE_VERSION = 1

    private val executor by lazy { Executors.newSingleThreadExecutor() }
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    @Volatile
    private var cachedSupported: List<EmojiItem>? = null

    @Volatile
    private var loadStarted = false

    private val pendingListeners = mutableListOf<(List<EmojiItem>) -> Unit>()

    fun defaultStarterRecents(): List<String> = listOf(
        "😂", "❤️", "🙏", "👍", "😭", "🥰", "🍜", "🇲🇲",
        "😊", "🔥", "✨", "🥳", "👌", "☕", "🪷", "🎉",
    )

    fun isRenderable(emoji: String): Boolean {
        val paint = Paint()
        return PaintCompat.hasGlyph(paint, emoji)
    }

    fun getImmediateOrPreload(context: Context, onReady: (List<EmojiItem>) -> Unit): List<EmojiItem> {
        cachedSupported?.let { return it }
        synchronized(pendingListeners) {
            cachedSupported?.let { return it }
            pendingListeners.add(onReady)
            if (!loadStarted) {
                loadStarted = true
                val appCtx = context.applicationContext
                executor.execute {
                    val loaded = loadOrBuildCache(appCtx)
                    val listeners: List<(List<EmojiItem>) -> Unit>
                    synchronized(pendingListeners) {
                        cachedSupported = loaded
                        listeners = pendingListeners.toList()
                        pendingListeners.clear()
                    }
                    mainHandler.post {
                        listeners.forEach { it(loaded) }
                    }
                }
            }
        }
        return filterSupported(fallbackStarterItems()) { hasGlyphSafe(Paint(), it) }
    }

    private fun loadOrBuildCache(context: Context): List<EmojiItem> {
        val cacheFile = cacheFileFor(context)
        if (cacheFile.exists()) {
            val cached = runCatching {
                cacheFile.inputStream().use { parseTsv(it) }
            }.getOrNull()
            if (!cached.isNullOrEmpty()) return cached
        }

        val raw = runCatching {
            context.assets.open(ASSET_NAME).use { parseTsv(it) }
        }.getOrElse { fallbackStarterItems() }

        val paint = Paint()
        val filtered = filterSupported(raw) { candidate -> hasGlyphSafe(paint, candidate) }
        writeCache(cacheFile, filtered)
        return filtered
    }

    private fun cacheFileFor(context: Context): File {
        val dpContext = context.createDeviceProtectedStorageContext()
        val dir = dpContext.cacheDir
        val versionCode = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            PackageInfoCompat.getLongVersionCode(info)
        }.getOrDefault(1L)
        val sanitizedIncremental = Build.VERSION.INCREMENTAL.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(dir, "emoji_v${CACHE_VERSION}_sdk${Build.VERSION.SDK_INT}_${sanitizedIncremental}_app$versionCode.tsv")
    }

    private fun writeCache(target: File, items: List<EmojiItem>) {
        runCatching {
            target.bufferedWriter(Charsets.UTF_8).use { writer ->
                for (item in items) {
                    writer.append(item.groupIndex.toString()).append('\t')
                        .append(item.base).append('\t')
                        .append(item.name).append('\t')
                        .append(item.searchText).append('\t')
                        .append(item.skinVariants.joinToString("|"))
                        .append('\n')
                }
            }
        }
    }

    private fun hasGlyphSafe(paint: Paint, emoji: String): Boolean {
        return PaintCompat.hasGlyph(paint, emoji)
    }

    internal fun parseTsv(input: InputStream): List<EmojiItem> {
        val result = ArrayList<EmojiItem>(1950)
        BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
            var line: String? = reader.readLine()
            while (line != null) {
                val trimmed = line.trim()
                if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                    val parts = trimmed.split('\t')
                    if (parts.size >= 4) {
                        val groupIdx = parts[0].toIntOrNull()
                        val emoji = parts[1]
                        val name = parts[2]
                        val keywords = parts[3]
                        val variants = if (parts.size >= 5 && parts[4].isNotEmpty()) {
                            parts[4].split('|').filter { it.isNotEmpty() }
                        } else {
                            emptyList()
                        }
                        if (groupIdx != null && groupIdx in 0..8 && emoji.isNotEmpty()) {
                            result.add(EmojiItem(groupIdx, emoji, name, keywords, variants))
                        }
                    }
                }
                line = reader.readLine()
            }
        }
        return result
    }

    internal fun filterSupported(items: List<EmojiItem>, hasGlyph: (String) -> Boolean): List<EmojiItem> {
        val filtered = ArrayList<EmojiItem>(items.size)
        for (item in items) {
            if (!hasGlyph(item.base)) continue
            val supportedVariants = if (item.skinVariants.isEmpty()) {
                emptyList()
            } else {
                val kept = item.skinVariants.filter(hasGlyph)
                if (kept.size == item.skinVariants.size) kept else emptyList()
            }
            filtered.add(item.copy(skinVariants = supportedVariants))
        }
        return filtered
    }

    fun search(items: List<EmojiItem>, rawQuery: String, limit: Int = 48): List<EmojiItem> {
        val query = rawQuery.trim().lowercase()
        if (query.isEmpty()) return emptyList()
        val tokens = query.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()

        val namePrefixMatches = ArrayList<EmojiItem>()
        val keywordMatches = ArrayList<EmojiItem>()

        for (item in items) {
            val haystack = item.searchText
            if (tokens.all { haystack.contains(it) }) {
                if (item.name.lowercase().startsWith(query)) {
                    namePrefixMatches.add(item)
                } else {
                    keywordMatches.add(item)
                }
            }
            if (namePrefixMatches.size + keywordMatches.size >= limit * 2) break
        }
        return (namePrefixMatches + keywordMatches).take(limit)
    }

    private fun fallbackStarterItems(): List<EmojiItem> = listOf(
        EmojiItem(0, "😂", "face with tears of joy", "face with tears of joy | haha | cry | laugh"),
        EmojiItem(0, "❤️", "red heart", "red heart | love | heart"),
        EmojiItem(0, "🥰", "smiling face with hearts", "smiling face with hearts | love"),
        EmojiItem(0, "😊", "smiling face with smiling eyes", "smiling face | smile | pyone"),
        EmojiItem(0, "😭", "loudly crying face", "loudly crying face | cry | ngou"),
        EmojiItem(1, "🙏", "folded hands", "folded hands | pray | thanks | mingalaba", listOf("🙏🏻", "🙏🏼", "🙏🏽", "🙏🏾", "🙏🏿")),
        EmojiItem(1, "👍", "thumbs up", "thumbs up | good | ok", listOf("👍🏻", "👍🏼", "👍🏽", "👍🏾", "👍🏿")),
        EmojiItem(3, "🍜", "steaming bowl", "steaming bowl | noodle | khao swe"),
        EmojiItem(3, "☕", "hot beverage", "hot beverage | coffee | tea"),
        EmojiItem(8, "🇲🇲", "flag: Myanmar (Burma)", "flag myanmar burma mm"),
    )
}
