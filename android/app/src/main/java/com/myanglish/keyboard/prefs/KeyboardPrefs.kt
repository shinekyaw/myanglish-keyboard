package com.myanglish.keyboard.prefs

import android.content.Context
import android.content.SharedPreferences
import com.myanglish.keyboard.ime.KeyboardThemeId

enum class InputMode(val displayLabel: String) {
    MYANGLISH("Myanglish"),
    MYANMAR_DIRECT("မြန်မာ"),
    ENGLISH("English"),
}

class KeyboardPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("myanglish_keyboard_prefs", Context.MODE_PRIVATE)

    var hapticFeedback: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC, true)
        set(value) = prefs.edit().putBoolean(KEY_HAPTIC, value).apply()

    var soundFeedback: Boolean
        get() = prefs.getBoolean(KEY_SOUND, false)
        set(value) = prefs.edit().putBoolean(KEY_SOUND, value).apply()

    var burmeseDigitsInSymbols: Boolean
        get() = prefs.getBoolean(KEY_BURMESE_DIGITS, false)
        set(value) = prefs.edit().putBoolean(KEY_BURMESE_DIGITS, value).apply()

    var lastInputMode: InputMode
        get() {
            val raw = prefs.getString(KEY_LAST_MODE, InputMode.MYANGLISH.name)
            return runCatching { InputMode.valueOf(raw ?: "") }.getOrDefault(InputMode.MYANGLISH)
        }
        set(value) = prefs.edit().putString(KEY_LAST_MODE, value.name).apply()

    var themeId: KeyboardThemeId
        get() = KeyboardThemeId.fromStored(prefs.getString(KEY_THEME_ID, KeyboardThemeId.SYSTEM.name))
        set(value) = prefs.edit().putString(KEY_THEME_ID, value.name).apply()

    var showKeyBorders: Boolean
        get() = prefs.getBoolean(KEY_KEY_BORDERS, true)
        set(value) = prefs.edit().putBoolean(KEY_KEY_BORDERS, value).apply()

    fun getRecentEmojis(): List<String> =
        decodeRecentEmojis(prefs.getString(KEY_RECENT_EMOJIS, null))

    fun recordRecentEmoji(emoji: String, maxSize: Int = MAX_RECENTS) {
        val updated = updateRecentList(getRecentEmojis(), emoji, maxSize)
        prefs.edit().putString(KEY_RECENT_EMOJIS, encodeRecentEmojis(updated)).apply()
    }

    fun getStickyEmojiVariants(): Map<String, String> =
        decodeStickyVariants(prefs.getString(KEY_STICKY_VARIANTS, null))

    fun setStickyEmojiVariant(base: String, variant: String) {
        val updated = getStickyEmojiVariants().toMutableMap()
        if (variant == base) {
            updated.remove(base)
        } else {
            updated[base] = variant
        }
        prefs.edit().putString(KEY_STICKY_VARIANTS, encodeStickyVariants(updated)).apply()
    }

    companion object {
        private const val KEY_HAPTIC = "haptic_feedback"
        private const val KEY_SOUND = "sound_feedback"
        private const val KEY_BURMESE_DIGITS = "burmese_digits_in_symbols"
        private const val KEY_LAST_MODE = "last_input_mode"
        private const val KEY_THEME_ID = "keyboard_theme_id"
        private const val KEY_KEY_BORDERS = "show_key_borders"
        private const val KEY_RECENT_EMOJIS = "recent_emojis_v1"
        private const val KEY_STICKY_VARIANTS = "sticky_emoji_variants_v1"

        private const val ITEM_SEP = "\u001F"
        private const val PAIR_SEP = "\u001E"
        const val MAX_RECENTS = 24

        internal fun updateRecentList(existing: List<String>, emoji: String, maxSize: Int = MAX_RECENTS): List<String> {
            if (emoji.isEmpty()) return existing
            val next = ArrayList<String>(minOf(existing.size + 1, maxSize))
            next.add(emoji)
            for (item in existing) {
                if (item != emoji && item.isNotEmpty()) {
                    next.add(item)
                    if (next.size >= maxSize) break
                }
            }
            return next
        }

        internal fun encodeRecentEmojis(list: List<String>): String =
            list.filter { it.isNotEmpty() }.joinToString(ITEM_SEP)

        internal fun decodeRecentEmojis(raw: String?): List<String> =
            if (raw.isNullOrEmpty()) emptyList() else raw.split(ITEM_SEP).filter { it.isNotEmpty() }

        internal fun encodeStickyVariants(map: Map<String, String>): String =
            map.entries
                .filter { it.key.isNotEmpty() && it.value.isNotEmpty() }
                .joinToString(ITEM_SEP) { "${it.key}$PAIR_SEP${it.value}" }

        internal fun decodeStickyVariants(raw: String?): Map<String, String> {
            if (raw.isNullOrEmpty()) return emptyMap()
            val out = LinkedHashMap<String, String>()
            for (entry in raw.split(ITEM_SEP)) {
                val idx = entry.indexOf(PAIR_SEP)
                if (idx > 0 && idx + 1 < entry.length) {
                    out[entry.substring(0, idx)] = entry.substring(idx + 1)
                }
            }
            return out
        }
    }
}
