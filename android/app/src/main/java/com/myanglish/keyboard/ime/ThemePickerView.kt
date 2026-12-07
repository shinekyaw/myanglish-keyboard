package com.myanglish.keyboard.ime

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.myanglish.keyboard.R

class ThemePickerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    var onThemeSelected: ((KeyboardThemeId) -> Unit)? = null
    var onToggleKeyBorders: ((Boolean) -> Unit)? = null
    var onCloseClick: (() -> Unit)? = null

    private val backBtn: ImageView
    private val titleView: TextView
    private val bordersChip: TextView
    private val swatchRow: LinearLayout
    private val cards = mutableListOf<ThemeSwatchCard>()

    private var activeThemeId: KeyboardThemeId = KeyboardThemeId.SYSTEM
    private var showBorders: Boolean = true
    private var activePalette: KeyboardPalette = KeyboardPalette.resolve(context, KeyboardThemeId.SYSTEM, true)

    init {
        orientation = VERTICAL
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(KeyboardView.BODY_HEIGHT_DP))
        setPadding(dp(8), dp(6), dp(8), dp(10))

        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(40))
        }

        backBtn = ImageView(context).apply {
            setImageResource(R.drawable.ic_key_arrow_left)
            contentDescription = "Back"
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LayoutParams(dp(40), dp(36))
            setOnClickListener { onCloseClick?.invoke() }
        }

        titleView = TextView(context).apply {
            text = "Themes"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(6)
            }
        }

        bordersChip = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener {
                showBorders = !showBorders
                onToggleKeyBorders?.invoke(showBorders)
            }
        }

        header.addView(backBtn)
        header.addView(titleView)
        header.addView(bordersChip)

        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        swatchRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(8), dp(2), dp(4))
        }
        scroll.addView(swatchRow)

        addView(header)
        addView(scroll)
    }

    fun bind(
        themeContext: Context,
        selectedTheme: KeyboardThemeId,
        keyBorders: Boolean,
        palette: KeyboardPalette,
    ) {
        activeThemeId = selectedTheme
        showBorders = keyBorders
        activePalette = palette

        setBackgroundColor(palette.surface)
        backBtn.setColorFilter(palette.text)
        titleView.setTextColor(palette.text)

        bordersChip.text = if (showBorders) "Key Borders: On" else "Key Borders: Off"
        bordersChip.setTextColor(if (showBorders) palette.pillSelectedText else palette.text)
        bordersChip.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(if (showBorders) palette.pillSelectedBg else palette.pillBg)
        }

        swatchRow.removeAllViews()
        cards.clear()
        for (id in KeyboardThemeId.entries) {
            val previewPalette = KeyboardPalette.resolve(themeContext, id, showBorders)
            val card = ThemeSwatchCard(
                context = context,
                themeId = id,
                palette = previewPalette,
                selected = id == selectedTheme,
                labelColor = palette.text,
            ) { chosen ->
                onThemeSelected?.invoke(chosen)
            }.apply {
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(8)
                }
            }
            cards.add(card)
            swatchRow.addView(card)
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()
}
