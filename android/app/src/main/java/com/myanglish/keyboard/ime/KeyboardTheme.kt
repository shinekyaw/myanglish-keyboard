package com.myanglish.keyboard.ime

import android.content.Context
import android.graphics.Color
import com.google.android.material.color.MaterialColors

enum class KeyboardThemeId(val displayName: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    JADE("Jade"),
    BAGAN_GOLD("Bagan Gold"),
    IRRAWADDY_BLUE("Irrawaddy Blue"),
    PADAUK_CORAL("Padauk Coral"),
    ;

    companion object {
        fun fromStored(raw: String?): KeyboardThemeId =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

data class KeyboardPalette(
    val surface: Int,
    val keyBg: Int,
    val keyFunctional: Int,
    val keyPressed: Int,
    val accent: Int,
    val onAccent: Int,
    val text: Int,
    val hint: Int,
    val pillBg: Int,
    val pillSelectedBg: Int,
    val pillSelectedText: Int,
    val popupBg: Int,
    val showKeyBorders: Boolean,
) {
    fun letterFill(pressed: Boolean): Int = when {
        pressed -> keyPressed
        !showKeyBorders -> Color.TRANSPARENT
        else -> keyBg
    }

    fun functionalFill(pressed: Boolean, active: Boolean = false): Int = when {
        pressed || active -> keyPressed
        !showKeyBorders -> Color.TRANSPARENT
        else -> keyFunctional
    }

    fun spaceFill(pressed: Boolean): Int = when {
        pressed -> keyPressed
        !showKeyBorders -> withAlpha(keyPressed, 72)
        else -> keyBg
    }

    fun accentFill(pressed: Boolean): Int = if (pressed) keyPressed else accent

    companion object {
        fun resolvePreset(themeId: KeyboardThemeId, showKeyBorders: Boolean): KeyboardPalette? = when (themeId) {
            KeyboardThemeId.SYSTEM -> null
            KeyboardThemeId.LIGHT -> fixed(
                surface = 0xFFECEFF3.toInt(),
                keyBg = 0xFFFFFFFF.toInt(),
                keyFunctional = 0xFFD7DEE6.toInt(),
                keyPressed = 0xFFBDD2EB.toInt(),
                accent = 0xFF1B6EF3.toInt(),
                onAccent = 0xFFFFFFFF.toInt(),
                text = 0xFF1A1E24.toInt(),
                hint = 0xFF5C6672.toInt(),
                showKeyBorders = showKeyBorders,
            )
            KeyboardThemeId.DARK -> fixed(
                surface = 0xFF14171B.toInt(),
                keyBg = 0xFF2A2F37.toInt(),
                keyFunctional = 0xFF1F232A.toInt(),
                keyPressed = 0xFF3E4754.toInt(),
                accent = 0xFF6EA8FE.toInt(),
                onAccent = 0xFF0A1B33.toInt(),
                text = 0xFFEDF1F5.toInt(),
                hint = 0xFF9BA5B4.toInt(),
                showKeyBorders = showKeyBorders,
            )
            KeyboardThemeId.JADE -> fixed(
                surface = 0xFF0D1F1B.toInt(),
                keyBg = 0xFF17342D.toInt(),
                keyFunctional = 0xFF112822.toInt(),
                keyPressed = 0xFF265549.toInt(),
                accent = 0xFF4FD1A5.toInt(),
                onAccent = 0xFF05291E.toInt(),
                text = 0xFFE4F5EF.toInt(),
                hint = 0xFF8CB5A7.toInt(),
                showKeyBorders = showKeyBorders,
            )
            KeyboardThemeId.BAGAN_GOLD -> fixed(
                surface = 0xFFF3EBE0.toInt(),
                keyBg = 0xFFFFFBF4.toInt(),
                keyFunctional = 0xFFE5D7C1.toInt(),
                keyPressed = 0xFFDFC18F.toInt(),
                accent = 0xFFB36A00.toInt(),
                onAccent = 0xFFFFFFFF.toInt(),
                text = 0xFF2E2212.toInt(),
                hint = 0xFF77634B.toInt(),
                showKeyBorders = showKeyBorders,
            )
            KeyboardThemeId.IRRAWADDY_BLUE -> fixed(
                surface = 0xFF0E1A2B.toInt(),
                keyBg = 0xFF1A2D48.toInt(),
                keyFunctional = 0xFF132238.toInt(),
                keyPressed = 0xFF2C4870.toInt(),
                accent = 0xFF6CB6FF.toInt(),
                onAccent = 0xFF071E38.toInt(),
                text = 0xFFE7F1FC.toInt(),
                hint = 0xFF8DA7C7.toInt(),
                showKeyBorders = showKeyBorders,
            )
            KeyboardThemeId.PADAUK_CORAL -> fixed(
                surface = 0xFFF7ECE8.toInt(),
                keyBg = 0xFFFFFDFC.toInt(),
                keyFunctional = 0xFFEAD4CD.toInt(),
                keyPressed = 0xFFF2BCAC.toInt(),
                accent = 0xFFC84B2A.toInt(),
                onAccent = 0xFFFFFFFF.toInt(),
                text = 0xFF2A1814.toInt(),
                hint = 0xFF7D5B53.toInt(),
                showKeyBorders = showKeyBorders,
            )
        }

        fun resolve(context: Context, themeId: KeyboardThemeId, showKeyBorders: Boolean): KeyboardPalette {
            resolvePreset(themeId, showKeyBorders)?.let { return it }
            return KeyboardPalette(
                surface = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurface, 0xFFEFF5F2.toInt()),
                keyBg = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurfaceContainerHighest, 0xFFFFFFFF.toInt()),
                keyFunctional = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurfaceVariant, 0xFFD5E2DD.toInt()),
                keyPressed = MaterialColors.getColor(context, com.google.android.material.R.attr.colorPrimaryContainer, 0xFF9CF2E4.toInt()),
                accent = MaterialColors.getColor(context, com.google.android.material.R.attr.colorPrimary, 0xFF006A60.toInt()),
                onAccent = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnPrimary, 0xFFFFFFFF.toInt()),
                text = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, 0xFF171D1B.toInt()),
                hint = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF54605C.toInt()),
                pillBg = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurfaceVariant, 0xFFDAE5E1.toInt()),
                pillSelectedBg = MaterialColors.getColor(context, com.google.android.material.R.attr.colorPrimaryContainer, 0xFF9CF2E4.toInt()),
                pillSelectedText = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnPrimaryContainer, 0xFF00201C.toInt()),
                popupBg = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurfaceVariant, 0xFFD5E2DD.toInt()),
                showKeyBorders = showKeyBorders,
            )
        }

        private fun fixed(
            surface: Int,
            keyBg: Int,
            keyFunctional: Int,
            keyPressed: Int,
            accent: Int,
            onAccent: Int,
            text: Int,
            hint: Int,
            showKeyBorders: Boolean,
        ): KeyboardPalette = KeyboardPalette(
            surface = surface,
            keyBg = keyBg,
            keyFunctional = keyFunctional,
            keyPressed = keyPressed,
            accent = accent,
            onAccent = onAccent,
            text = text,
            hint = hint,
            pillBg = keyFunctional,
            pillSelectedBg = keyPressed,
            pillSelectedText = text,
            popupBg = keyFunctional,
            showKeyBorders = showKeyBorders,
        )

        private fun withAlpha(color: Int, alpha: Int): Int =
            (color and 0x00FFFFFF) or ((alpha and 0xFF) shl 24)
    }
}
