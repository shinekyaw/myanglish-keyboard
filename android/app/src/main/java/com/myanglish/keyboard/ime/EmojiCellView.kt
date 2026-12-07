package com.myanglish.keyboard.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.text.TextPaint
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View

/**
 * Lightweight RecyclerView grid cell rendering a single emoji directly via Canvas/TextPaint
 * without TextView/StaticLayout allocation overhead, plus a subtle corner marker when
 * Fitzpatrick skin-tone variants exist.
 */
class EmojiCellView(context: Context) : View(context) {

    var displayEmoji: String = ""
        private set
    var item: EmojiItem? = null
        private set

    var onTap: ((EmojiItem, String) -> Unit)? = null
    var onLongPressStart: ((EmojiCellView, EmojiItem) -> Boolean)? = null
    var onDragMovePopup: ((Float, Float) -> Unit)? = null
    var onDragReleasePopup: (() -> Unit)? = null

    private var palette: KeyboardPalette = KeyboardPalette.resolve(context, KeyboardThemeId.SYSTEM, true)
    private var pressedState = false
    private var popupTrackingActive = false

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cornerPath = Path()
    private val cornerPx = dpF(5f)
    private val cornerInsetPx = dpF(3f)
    private val highlightPadPx = dpF(2f)
    private val highlightRadiusPx = dpF(8f)

    private val emojiPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = sp(23f)
    }

    init {
        isClickable = true
        isLongClickable = true
        setOnClickListener {
            val current = item ?: return@setOnClickListener
            onTap?.invoke(current, displayEmoji)
        }
        setOnLongClickListener {
            val current = item ?: return@setOnLongClickListener false
            if (current.skinVariants.isEmpty()) return@setOnLongClickListener false
            val opened = onLongPressStart?.invoke(this, current) == true
            if (opened) {
                popupTrackingActive = true
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            opened
        }
    }

    fun bind(newItem: EmojiItem, resolvedEmoji: String, newPalette: KeyboardPalette) {
        item = newItem
        displayEmoji = resolvedEmoji
        palette = newPalette
        contentDescription = newItem.name
        popupTrackingActive = false
        pressedState = false
        invalidate()
    }

    fun applyPalette(newPalette: KeyboardPalette) {
        palette = newPalette
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressedState = true
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (popupTrackingActive) {
                    onDragMovePopup?.invoke(event.rawX, event.rawY)
                    return true
                }
            }
            MotionEvent.ACTION_UP -> {
                pressedState = false
                invalidate()
                if (popupTrackingActive) {
                    popupTrackingActive = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    onDragReleasePopup?.invoke()
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                pressedState = false
                invalidate()
                if (popupTrackingActive) {
                    popupTrackingActive = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (pressedState) {
            bgPaint.color = palette.keyPressed
            canvas.drawRoundRect(
                highlightPadPx,
                highlightPadPx,
                width - highlightPadPx,
                height - highlightPadPx,
                highlightRadiusPx,
                highlightRadiusPx,
                bgPaint,
            )
        }

        if (displayEmoji.isNotEmpty()) {
            val fm = emojiPaint.fontMetrics
            val cy = height / 2f - (fm.ascent + fm.descent) / 2f
            emojiPaint.color = Color.BLACK
            canvas.drawText(displayEmoji, width / 2f, cy, emojiPaint)
        }

        if (item?.skinVariants?.isNotEmpty() == true) {
            val right = width - cornerInsetPx
            val bottom = height - cornerInsetPx
            cornerPath.reset()
            cornerPath.moveTo(right - cornerPx, bottom)
            cornerPath.lineTo(right, bottom - cornerPx)
            cornerPath.lineTo(right, bottom)
            cornerPath.close()
            cornerPaint.color = palette.hint
            canvas.drawPath(cornerPath, cornerPaint)
        }
    }

    private fun dpF(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private fun sp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
}
