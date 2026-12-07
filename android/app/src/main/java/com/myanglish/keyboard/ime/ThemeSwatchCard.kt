package com.myanglish.keyboard.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Shared visual theme preview card used both in the Settings theme gallery
 * and in the inline IME ThemePickerView.
 */
class ThemeSwatchCard(
    context: Context,
    val themeId: KeyboardThemeId,
    private val palette: KeyboardPalette,
    selected: Boolean,
    private val labelColor: Int,
    private val onSelect: (KeyboardThemeId) -> Unit,
) : LinearLayout(context) {

    private val previewView: MiniKeyboardCanvas
    private val titleView: TextView

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(6), dp(6), dp(6), dp(6))

        previewView = MiniKeyboardCanvas(context, palette).apply {
            layoutParams = LayoutParams(dp(92), dp(58))
        }
        titleView = TextView(context).apply {
            text = themeId.displayName
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(labelColor)
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(0, dp(4), 0, 0)
        }

        addView(previewView)
        addView(titleView)
        setSelectedState(selected)
        setOnClickListener { onSelect(themeId) }
    }

    fun setSelectedState(selected: Boolean) {
        background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            if (selected) {
                setStroke(dp(2), palette.accent)
            }
        }
    }

    fun updateBorders(showBorders: Boolean) {
        previewView.updateBorders(showBorders)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private class MiniKeyboardCanvas(
        context: Context,
        private var palette: KeyboardPalette,
    ) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()

        fun updateBorders(showBorders: Boolean) {
            palette = palette.copy(showKeyBorders = showBorders)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val corner = dp(8).toFloat()
            rect.set(0f, 0f, width.toFloat(), height.toFloat())
            paint.color = palette.surface
            canvas.drawRoundRect(rect, corner, corner, paint)

            val pad = dpF(5f)
            val gap = dpF(2.5f)
            val rows = 3
            val rowH = (height - pad * 2f - gap * (rows - 1)) / rows
            val keyCorner = dpF(3f)

            // Row 0 & Row 1: 5 mini letter keys
            for (r in 0..1) {
                val cols = if (r == 0) 5 else 4
                val insetX = if (r == 1) dpF(4f) else 0f
                val availW = width - (pad + insetX) * 2f - gap * (cols - 1)
                val kw = availW / cols
                val y = pad + r * (rowH + gap)
                for (c in 0 until cols) {
                    val x = pad + insetX + c * (kw + gap)
                    rect.set(x, y, x + kw, y + rowH)
                    paint.color = palette.letterFill(false)
                    canvas.drawRoundRect(rect, keyCorner, keyCorner, paint)
                }
            }

            // Row 2: functional + space + accent
            val y2 = pad + 2 * (rowH + gap)
            val usableW = width - pad * 2f - gap * 2f
            val funcW = usableW * 0.22f
            val spaceW = usableW * 0.54f
            val accentW = usableW * 0.24f

            rect.set(pad, y2, pad + funcW, y2 + rowH)
            paint.color = palette.functionalFill(false)
            canvas.drawRoundRect(rect, keyCorner, keyCorner, paint)

            val sx = pad + funcW + gap
            rect.set(sx, y2, sx + spaceW, y2 + rowH)
            paint.color = palette.spaceFill(false)
            canvas.drawRoundRect(rect, keyCorner, keyCorner, paint)

            val ax = sx + spaceW + gap
            rect.set(ax, y2, ax + accentW, y2 + rowH)
            paint.color = palette.accentFill(false)
            canvas.drawRoundRect(rect, keyCorner, keyCorner, paint)
        }

        private fun dp(value: Int): Int = dpF(value.toFloat()).toInt()

        private fun dpF(value: Float): Float =
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
    }
}
