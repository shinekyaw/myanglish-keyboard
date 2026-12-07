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

    companion object {
        private const val KEY_HAPTIC = "haptic_feedback"
        private const val KEY_SOUND = "sound_feedback"
        private const val KEY_BURMESE_DIGITS = "burmese_digits_in_symbols"
        private const val KEY_LAST_MODE = "last_input_mode"
        private const val KEY_THEME_ID = "keyboard_theme_id"
        private const val KEY_KEY_BORDERS = "show_key_borders"
    }
}
