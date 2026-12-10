package com.myanglish.keyboard.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.GridLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.myanglish.keyboard.R
import com.myanglish.keyboard.prefs.InputMode
import kotlin.math.abs
import kotlin.math.min

class KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var onKeyPress: ((KeySpec, String) -> Unit)? = null
    var onFeedback: (() -> Unit)? = null

    private data class PlacedKey(
        val spec: KeySpec,
        val rect: RectF,
    )

    private data class MyanmarMetricsCache(
        val fontSizePx: Float,
        val refAscentTop: Float,
        val refDescentBottom: Float,
        val baselineOffsetFromCenter: Float,
        val refInkHeight: Float,
    )

    private var rows: List<List<KeySpec>> = emptyList()
    private var placedKeys: List<PlacedKey> = emptyList()
    private var shifted: Boolean = false
    private var capsLock: Boolean = false
    private var currentMode: InputMode = InputMode.MYANGLISH
    private var enterActionKind: EnterActionKind = EnterActionKind.RETURN
    private var hideKeyPreview: Boolean = false

    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var pressedKey: PlacedKey? = null
    private var longPressTriggered = false

    private val handler = Handler(Looper.getMainLooper())
    private var repeatRunnable: Runnable? = null
    private var longPressRunnable: Runnable? = null

    private var previewPopup: PopupWindow? = null
    private var previewText: TextView? = null
    private var altPopup: PopupWindow? = null
    private var altOptionViews: List<Pair<String, TextView>> = emptyList()
    private var selectedAltIndex: Int = -1

    private var palette: KeyboardPalette = KeyboardPalette.resolve(context, KeyboardThemeId.SYSTEM, true)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val myanmarPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        // getTextBounds measures from left origin (0, 0), so LEFT alignment matches inkCenterOffsetX
        textAlign = Paint.Align.LEFT
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        textSize = sp(9.5f)
    }

    private val tmpBounds = Rect()
    private val myanmarRefCache = mutableMapOf<Float, MyanmarMetricsCache>()
    private val myanmarDigitCache = mutableMapOf<Float, MyanmarMetricsCache>()

    private val iconShift: Drawable? = loadDrawable(R.drawable.ic_key_shift)
    private val iconShiftFilled: Drawable? = loadDrawable(R.drawable.ic_key_shift_filled)
    private val iconCapsLock: Drawable? = loadDrawable(R.drawable.ic_key_capslock)
    private val iconBackspace: Drawable? = loadDrawable(R.drawable.ic_key_backspace)
    private val iconReturn: Drawable? = loadDrawable(R.drawable.ic_key_return)
    private val iconSearch: Drawable? = loadDrawable(R.drawable.ic_key_search)
    private val iconGlobe: Drawable? = loadDrawable(R.drawable.ic_key_globe)
    private val iconEmojiMini: Drawable? = loadDrawable(R.drawable.ic_toolbar_emoji)

    private fun loadDrawable(resId: Int): Drawable? =
        ContextCompat.getDrawable(context, resId)?.mutate()?.let { DrawableCompat.wrap(it) }

    fun setPalette(newPalette: KeyboardPalette) {
        palette = newPalette
        previewText?.let { tv ->
            tv.setTextColor(palette.text)
            (tv.background as? GradientDrawable)?.setColor(palette.keyPressed)
        }
        invalidate()
    }

    fun setKeyboardState(
        mode: InputMode,
        newRows: List<List<KeySpec>>,
        isShifted: Boolean,
        isCapsLock: Boolean,
        enterAction: EnterActionKind = EnterActionKind.RETURN,
        hidePreviewPopup: Boolean = false,
    ) {
        currentMode = mode
        rows = newRows
        shifted = isShifted
        capsLock = isCapsLock
        enterActionKind = enterAction
        hideKeyPreview = hidePreviewPopup
        if (hideKeyPreview) {
            dismissKeyPreview()
        }
        layoutKeys(width, height)
        requestLayout()
        invalidate()
    }

    fun updateShift(isShifted: Boolean, isCapsLock: Boolean) {
        shifted = isShifted
        capsLock = isCapsLock
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredW = MeasureSpec.getSize(widthMeasureSpec)
        val desiredH = dp(BODY_HEIGHT_DP)
        setMeasuredDimension(desiredW, resolveSize(desiredH, heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutKeys(w, h)
    }

    private fun layoutKeys(w: Int, h: Int) {
        if (w <= 0 || h <= 0 || rows.isEmpty()) {
            placedKeys = emptyList()
            return
        }
        val hGap = dp(4).toFloat()
        val vGap = dp(5).toFloat()
        val sidePad = dp(4).toFloat()
        val topPad = dp(5).toFloat()
        val bottomPad = dp(5).toFloat()

        val rowHeight = (h - topPad - bottomPad - vGap * (rows.size - 1)) / rows.size
        val built = mutableListOf<PlacedKey>()

        rows.forEachIndexed { rIdx, row ->
            val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
            val usableWidth = w - sidePad * 2f - hGap * (row.size - 1)
            val y = topPad + rIdx * (rowHeight + vGap)
            var x = sidePad
            for (spec in row) {
                val kw = usableWidth * (spec.weight / totalWeight)
                built.add(PlacedKey(spec, RectF(x, y, x + kw, y + rowHeight)))
                x += kw + hGap
            }
        }
        placedKeys = built
    }

    private fun metricsFor(reference: String, cache: MutableMap<Float, MyanmarMetricsCache>, fontSize: Float): MyanmarMetricsCache {
        return cache.getOrPut(fontSize) {
            myanmarPaint.textSize = fontSize
            myanmarPaint.getTextBounds(reference, 0, reference.length, tmpBounds)
            val inkMid = (tmpBounds.top + tmpBounds.bottom) / 2f
            MyanmarMetricsCache(
                fontSizePx = fontSize,
                refAscentTop = tmpBounds.top.toFloat(),
                refDescentBottom = tmpBounds.bottom.toFloat(),
                // Baseline offset so the whole Myanmar glyph set shares one balanced center
                baselineOffsetFromCenter = -inkMid,
                refInkHeight = tmpBounds.height().toFloat().coerceAtLeast(1f),
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(palette.surface)
        val defaultCorner = dp(7).toFloat()

        for (pk in placedKeys) {
            val spec = pk.spec
            if (spec.action == KeyAction.NONE) continue
            val isPressed = pk == pressedKey
            val shiftActive = spec.action == KeyAction.SHIFT && (shifted || capsLock)
            val corner = if (spec.isPill) min(pk.rect.width(), pk.rect.height()) / 2f else defaultCorner

            bgPaint.color = when {
                spec.isAccent -> palette.accentFill(isPressed)
                spec.action == KeyAction.SPACE -> palette.spaceFill(isPressed)
                spec.isFunctional -> palette.functionalFill(isPressed, shiftActive)
                else -> palette.letterFill(isPressed)
            }
            if (bgPaint.color != Color.TRANSPARENT) {
                canvas.drawRoundRect(pk.rect, corner, corner, bgPaint)
            }

            val label = displayLabelFor(spec)
            val hint = spec.hint
            if (hint != null && !spec.isFunctional) {
                hintPaint.color = palette.hint
                canvas.drawText(
                    hint,
                    pk.rect.right - dpF(4f),
                    pk.rect.top + dpF(10.5f),
                    hintPaint,
                )
            }

            val textColor = if (spec.isAccent && !isPressed) palette.onAccent else palette.text
            textPaint.color = textColor
            myanmarPaint.color = textColor

            val vectorIcon = iconForAction(spec.action)
            if (vectorIcon != null) {
                drawKeyIcon(canvas, pk.rect, vectorIcon, textColor)
                continue
            }

            val resolvedLabel = if (spec.action == KeyAction.ENTER) {
                when (enterActionKind) {
                    EnterActionKind.GO -> "Go"
                    EnterActionKind.NEXT -> "Next"
                    EnterActionKind.DONE -> "Done"
                    EnterActionKind.SEND -> "Send"
                    EnterActionKind.RETURN, EnterActionKind.SEARCH -> label
                }
            } else {
                label
            }

            val isMyanmar = KeyboardLayouts.isMyanmarText(resolvedLabel)
            val baseSp = when {
                spec.action == KeyAction.SPACE -> if (resolvedLabel == "␣") 18f else 14f
                spec.action == KeyAction.ENTER -> 13.5f
                spec.isFunctional || spec.isAccent -> if (isMyanmar) 14.5f else 16f
                isMyanmar -> 20f
                resolvedLabel.length > 2 -> 13f
                else -> 19.5f
            }
            val fontPx = sp(baseSp)
            textPaint.textSize = fontPx

            if (spec.longPressOpensEmoji && iconEmojiMini != null) {
                val miniSize = dp(12)
                val top = (pk.rect.top + dpF(5f)).toInt()
                val left = (pk.rect.centerX() - miniSize / 2f).toInt()
                DrawableCompat.setTint(iconEmojiMini, palette.hint)
                iconEmojiMini.setBounds(left, top, left + miniSize, top + miniSize)
                iconEmojiMini.draw(canvas)

                val lowerCenterY = (top + miniSize + pk.rect.bottom) / 2f
                val cy = lowerCenterY - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(resolvedLabel, pk.rect.centerX(), cy, textPaint)
            } else if (isMyanmar && !spec.isFunctional && spec.action != KeyAction.SPACE) {
                drawMyanmarKeycapLabel(canvas, pk.rect, resolvedLabel, fontPx)
            } else {
                val cx = pk.rect.centerX()
                val cy = pk.rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(resolvedLabel, cx, cy, textPaint)
            }
        }
    }

    /**
     * Render Myanmar keycap glyphs using a shared core-consonant baseline and per-glyph ink bounds
     * so standard characters stay full-sized and dead-center while wide/tall stacks (ဪ, ဏ္ဍ, ၎င်း)
     * scale smoothly inside the cell.
     */
    private fun drawMyanmarKeycapLabel(
        canvas: Canvas,
        rect: RectF,
        label: String,
        fontPx: Float,
    ) {
        val refCache = if (KeyboardLayouts.isBurmeseDigitsOnly(label)) {
            metricsFor("၁၂၃၄၅၆၇၈၉၀", myanmarDigitCache, fontPx)
        } else {
            metricsFor(KeyboardLayouts.burmeseBaselineReference, myanmarRefCache, fontPx)
        }

        myanmarPaint.textSize = fontPx
        myanmarPaint.getTextBounds(label, 0, label.length, tmpBounds)
        val inkW = tmpBounds.width().toFloat().coerceAtLeast(1f)
        val inkH = tmpBounds.height().toFloat().coerceAtLeast(1f)

        val availW = (rect.width() - dp(7).toFloat()).coerceAtLeast(1f)
        val availH = (rect.height() - dp(7).toFloat()).coerceAtLeast(1f)

        val scale = min(
            1f,
            min(
                availW / inkW,
                availH / inkH,
            ),
        )

        val baselineY = if (inkH > refCache.refInkHeight * 1.15f) {
            // Center oversized multi-tier stacks by their own vertical ink center so they never clip
            val ownInkMid = (tmpBounds.top + tmpBounds.bottom) / 2f
            rect.centerY() - ownInkMid * scale
        } else {
            rect.centerY() + refCache.baselineOffsetFromCenter * scale
        }
        val inkCenterOffsetX = (tmpBounds.left + tmpBounds.right) / 2f

        canvas.save()
        canvas.translate(rect.centerX() - inkCenterOffsetX * scale, baselineY)
        canvas.scale(scale, scale)
        canvas.drawText(label, 0f, 0f, myanmarPaint)
        canvas.restore()
    }

    private fun iconForAction(action: KeyAction): Drawable? = when (action) {
        KeyAction.SHIFT -> when {
            capsLock -> iconCapsLock
            shifted -> iconShiftFilled
            else -> iconShift
        }
        KeyAction.BACKSPACE -> iconBackspace
        KeyAction.ENTER -> when (enterActionKind) {
            EnterActionKind.SEARCH -> iconSearch
            EnterActionKind.RETURN -> iconReturn
            EnterActionKind.GO, EnterActionKind.NEXT, EnterActionKind.DONE, EnterActionKind.SEND -> null
        }
        KeyAction.MODE_SWITCH -> iconGlobe
        else -> null
    }

    private fun drawKeyIcon(canvas: Canvas, rect: RectF, icon: Drawable, tintColor: Int) {
        val side = min(dp(22).toFloat(), min(rect.width(), rect.height()) * 0.56f).toInt()
        val left = (rect.centerX() - side / 2f).toInt()
        val top = (rect.centerY() - side / 2f).toInt()
        DrawableCompat.setTint(icon, tintColor)
        icon.setBounds(left, top, left + side, top + side)
        icon.draw(canvas)
    }

    private fun displayLabelFor(spec: KeySpec): String {
        if (spec.action == KeyAction.SHIFT) {
            return if (capsLock) "⇪" else "⇧"
        }
        if (shifted) {
            spec.shiftLabel?.let { return it }
            if (spec.action == KeyAction.CHAR && spec.label.length == 1 && spec.label[0] in 'a'..'z') {
                return spec.label.uppercase()
            }
        }
        return spec.label
    }

    private fun outputFor(spec: KeySpec): String {
        if (shifted) {
            spec.shiftOutput?.let { return it }
            if (spec.action == KeyAction.CHAR && spec.output.length == 1 && spec.output[0] in 'a'..'z') {
                return spec.output.uppercase()
            }
        }
        return spec.output
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                val pk = findKeyAt(event.x, event.y) ?: return false
                pressedKey = pk
                longPressTriggered = false
                onFeedback?.invoke()
                showKeyPreview(pk)
                invalidate()

                if (pk.spec.action == KeyAction.BACKSPACE) {
                    onKeyPress?.invoke(pk.spec, pk.spec.output)
                    scheduleBackspaceRepeat(pk)
                } else if (pk.spec.longPressOptions.isNotEmpty() || pk.spec.longPressOpensEmoji) {
                    scheduleLongPressPopup(pk)
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (altPopup?.isShowing == true) {
                    updateAltPopupSelection(event.rawX, event.rawY)
                    return true
                }
                val idx = event.findPointerIndex(activePointerId)
                if (idx >= 0) {
                    val moved = findKeyAt(event.getX(idx), event.getY(idx))
                    if (moved != pressedKey && moved != null && pressedKey?.spec?.action != KeyAction.BACKSPACE) {
                        cancelPendingTimers()
                        pressedKey = moved
                        showKeyPreview(moved)
                        invalidate()
                        if (moved.spec.longPressOptions.isNotEmpty() || moved.spec.longPressOpensEmoji) {
                            scheduleLongPressPopup(moved)
                        }
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                cancelPendingTimers()
                dismissKeyPreview()
                val pk = pressedKey
                if (altPopup?.isShowing == true) {
                    val chosen = altOptionViews.getOrNull(selectedAltIndex)?.first
                    dismissAltPopup()
                    if (pk != null && chosen != null) {
                        if (chosen == EMOJI_OPTION_TOKEN) {
                            onKeyPress?.invoke(pk.spec.copy(action = KeyAction.EMOJI), "")
                        } else {
                            onKeyPress?.invoke(pk.spec.copy(action = KeyAction.CHAR), chosen)
                        }
                    }
                } else if (pk != null && !longPressTriggered && pk.spec.action != KeyAction.BACKSPACE) {
                    onKeyPress?.invoke(pk.spec, outputFor(pk.spec))
                }
                pressedKey = null
                activePointerId = MotionEvent.INVALID_POINTER_ID
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelPendingTimers()
                dismissKeyPreview()
                dismissAltPopup()
                pressedKey = null
                activePointerId = MotionEvent.INVALID_POINTER_ID
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun findKeyAt(x: Float, y: Float): PlacedKey? {
        for (pk in placedKeys) {
            if (pk.rect.contains(x, y)) {
                return if (pk.spec.action == KeyAction.NONE) null else pk
            }
        }
        var best: PlacedKey? = null
        var bestDist = Float.MAX_VALUE
        for (pk in placedKeys) {
            if (pk.spec.action == KeyAction.NONE) continue
            val dx = x - pk.rect.centerX()
            val dy = y - pk.rect.centerY()
            val d = dx * dx + dy * dy
            if (d < bestDist) {
                bestDist = d
                best = pk
            }
        }
        return best
    }

    private fun scheduleBackspaceRepeat(pk: PlacedKey) {
        val runnable = object : Runnable {
            override fun run() {
                if (pressedKey == pk) {
                    onKeyPress?.invoke(pk.spec, pk.spec.output)
                    handler.postDelayed(this, 65L)
                }
            }
        }
        repeatRunnable = runnable
        handler.postDelayed(runnable, 380L)
    }

    private fun scheduleLongPressPopup(pk: PlacedKey) {
        val runnable = Runnable {
            if (pressedKey == pk) {
                longPressTriggered = true
                dismissKeyPreview()
                showAltPopup(pk)
            }
        }
        longPressRunnable = runnable
        handler.postDelayed(runnable, ViewConfiguration.getLongPressTimeout().toLong().coerceAtMost(350L))
    }

    private fun cancelPendingTimers() {
        repeatRunnable?.let { handler.removeCallbacks(it) }
        longPressRunnable?.let { handler.removeCallbacks(it) }
        repeatRunnable = null
        longPressRunnable = null
    }

    private fun showKeyPreview(pk: PlacedKey) {
        if (hideKeyPreview || pk.spec.action == KeyAction.NONE || pk.spec.isFunctional || pk.spec.action == KeyAction.SPACE || pk.spec.isAccent) {
            dismissKeyPreview()
            return
        }
        val tv = previewText ?: TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTextColor(palette.text)
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(palette.keyPressed)
            }
        }.also { previewText = it }

        tv.setTextColor(palette.text)
        (tv.background as? GradientDrawable)?.setColor(palette.keyPressed)

        tv.text = displayLabelFor(pk.spec)
        val pw = dp(48)
        val ph = dp(52)
        val popup = previewPopup ?: PopupWindow(tv, pw, ph, false).apply {
            isTouchable = false
            isClippingEnabled = false
        }.also { previewPopup = it }

        val loc = IntArray(2)
        getLocationInWindow(loc)
        val x = (loc[0] + pk.rect.centerX() - pw / 2f).toInt()
        val y = (loc[1] + pk.rect.top - ph - dp(4)).toInt()
        if (popup.isShowing) {
            popup.update(x, y, pw, ph)
        } else if (windowToken != null) {
            popup.showAtLocation(this, Gravity.NO_GRAVITY, x, y)
        }
    }

    private fun dismissKeyPreview() {
        previewPopup?.dismiss()
    }

    private fun showAltPopup(pk: PlacedKey) {
        val options = buildList {
            if (pk.spec.longPressOpensEmoji) add(EMOJI_OPTION_TOKEN)
            addAll(pk.spec.longPressOptions)
        }
        if (options.isEmpty() || windowToken == null) return

        val cols = min(options.size, 5)
        val grid = GridLayout(context).apply {
            columnCount = cols
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(palette.popupBg)
            }
        }
        val views = options.mapIndexed { idx, opt ->
            val tv = TextView(context).apply {
                text = if (opt == EMOJI_OPTION_TOKEN) "😊" else KeyboardLayouts.displayGlyph(opt)
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setTextColor(palette.text)
                setPadding(dp(11), dp(7), dp(11), dp(7))
                background = GradientDrawable().apply {
                    cornerRadius = dp(8).toFloat()
                    setColor(if (idx == 0) palette.keyPressed else Color.TRANSPARENT)
                }
            }
            grid.addView(tv)
            opt to tv
        }
        altOptionViews = views
        selectedAltIndex = 0

        grid.measure(
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        val pw = grid.measuredWidth
        val ph = grid.measuredHeight
        val popup = PopupWindow(grid, pw, ph, false).apply {
            isTouchable = false
            isClippingEnabled = true
        }
        altPopup = popup

        val loc = IntArray(2)
        getLocationInWindow(loc)
        val x = (loc[0] + pk.rect.centerX() - pw / 2f).toInt().coerceIn(dp(4), (width - pw - dp(4)).coerceAtLeast(dp(4)))
        val y = (loc[1] + pk.rect.top - ph - dp(6)).toInt()
        popup.showAtLocation(this, Gravity.NO_GRAVITY, x, y)
    }

    private fun updateAltPopupSelection(rawX: Float, rawY: Float) {
        if (altOptionViews.isEmpty()) return
        var bestIdx = selectedAltIndex
        var bestDist = Float.MAX_VALUE
        val loc = IntArray(2)
        altOptionViews.forEachIndexed { idx, (_, view) ->
            view.getLocationOnScreen(loc)
            val cx = loc[0] + view.width / 2f
            val cy = loc[1] + view.height / 2f
            val dx = abs(rawX - cx)
            val dy = abs(rawY - cy)
            val dist = dx * dx + dy * dy
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = idx
            }
        }
        if (bestIdx != selectedAltIndex) {
            selectedAltIndex = bestIdx
            altOptionViews.forEachIndexed { idx, (_, view) ->
                (view.background as? GradientDrawable)?.setColor(
                    if (idx == selectedAltIndex) palette.keyPressed else Color.TRANSPARENT,
                )
            }
        }
    }

    private fun dismissAltPopup() {
        altPopup?.dismiss()
        altPopup = null
        altOptionViews = emptyList()
        selectedAltIndex = -1
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cancelPendingTimers()
        dismissKeyPreview()
        dismissAltPopup()
    }

    private fun dp(value: Int): Int =
        dpF(value.toFloat()).toInt()

    private fun dpF(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    companion object {
        const val BODY_HEIGHT_DP = 240
        private const val EMOJI_OPTION_TOKEN = "__EMOJI__"
    }
}
