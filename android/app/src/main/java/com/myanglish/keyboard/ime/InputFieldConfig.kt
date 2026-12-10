package com.myanglish.keyboard.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.myanglish.keyboard.prefs.InputMode

enum class InputFieldKind {
    TEXT,
    EMAIL,
    URI,
    PASSWORD,
    NUMBER,
    PHONE,
    DATETIME,
}

enum class DateTimeVariation {
    NORMAL,
    DATE,
    TIME,
}

data class InputFieldConfig(
    val kind: InputFieldKind,
    val allowDecimal: Boolean = false,
    val allowSigned: Boolean = false,
    val isPin: Boolean = false,
    val dateTimeVariation: DateTimeVariation = DateTimeVariation.NORMAL,
    val isPassword: Boolean = false,
    val noSuggestions: Boolean = false,
    val autoCapitalize: Boolean = false,
) {
    val isNumpad: Boolean
        get() = kind == InputFieldKind.NUMBER || kind == InputFieldKind.PHONE || kind == InputFieldKind.DATETIME

    val baseLayer: KeyboardLayer
        get() = if (isNumpad) KeyboardLayer.NUMPAD else KeyboardLayer.ALPHA

    val defaultMode: InputMode?
        get() = when {
            isNumpad || isPassword || kind == InputFieldKind.EMAIL || kind == InputFieldKind.URI -> InputMode.ENGLISH
            noSuggestions -> null
            else -> null
        }

    val persistModeChanges: Boolean
        get() = !isNumpad && !isPassword && kind != InputFieldKind.EMAIL && kind != InputFieldKind.URI

    val allowMyanglish: Boolean
        get() = !isNumpad && !isPassword && !noSuggestions

    val hideKeyPreview: Boolean
        get() = isPassword

    val showModeChips: Boolean
        get() = !isNumpad

    val hideMyanglishChip: Boolean
        get() = isPassword || noSuggestions

    val showEmojiButton: Boolean
        get() = !isNumpad && !isPassword

    companion object {
        val TEXT = InputFieldConfig(kind = InputFieldKind.TEXT)

        fun fromEditorInfo(info: EditorInfo?): InputFieldConfig {
            val inputType = info?.inputType ?: 0
            if (inputType == InputType.TYPE_NULL || inputType == 0) {
                return TEXT
            }

            val clazz = inputType and InputType.TYPE_MASK_CLASS
            val variation = inputType and InputType.TYPE_MASK_VARIATION
            val flags = inputType and InputType.TYPE_MASK_FLAGS

            return when (clazz) {
                InputType.TYPE_CLASS_NUMBER -> {
                    val isPin = variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
                    InputFieldConfig(
                        kind = InputFieldKind.NUMBER,
                        allowDecimal = !isPin && (flags and InputType.TYPE_NUMBER_FLAG_DECIMAL) != 0,
                        allowSigned = !isPin && (flags and InputType.TYPE_NUMBER_FLAG_SIGNED) != 0,
                        isPin = isPin,
                        isPassword = isPin,
                        noSuggestions = true,
                    )
                }
                InputType.TYPE_CLASS_PHONE -> InputFieldConfig(
                    kind = InputFieldKind.PHONE,
                    noSuggestions = true,
                )
                InputType.TYPE_CLASS_DATETIME -> {
                    val dtVar = when (variation) {
                        InputType.TYPE_DATETIME_VARIATION_DATE -> DateTimeVariation.DATE
                        InputType.TYPE_DATETIME_VARIATION_TIME -> DateTimeVariation.TIME
                        else -> DateTimeVariation.NORMAL
                    }
                    InputFieldConfig(
                        kind = InputFieldKind.DATETIME,
                        dateTimeVariation = dtVar,
                        noSuggestions = true,
                    )
                }
                else -> {
                    val isPassword = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                        variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                        variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    val kind = when {
                        isPassword -> InputFieldKind.PASSWORD
                        variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> InputFieldKind.EMAIL
                        variation == InputType.TYPE_TEXT_VARIATION_URI -> InputFieldKind.URI
                        else -> InputFieldKind.TEXT
                    }
                    val noSuggestions = isPassword ||
                        (flags and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0
                    val autoCap = !isPassword &&
                        kind == InputFieldKind.TEXT &&
                        ((flags and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) != 0 ||
                            (flags and InputType.TYPE_TEXT_FLAG_CAP_WORDS) != 0 ||
                            (flags and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0)
                    InputFieldConfig(
                        kind = kind,
                        isPassword = isPassword,
                        noSuggestions = noSuggestions,
                        autoCapitalize = autoCap,
                    )
                }
            }
        }
    }
}
