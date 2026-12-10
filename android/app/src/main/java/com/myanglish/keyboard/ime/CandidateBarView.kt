package com.myanglish.keyboard.ime

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.myanglish.keyboard.R
import com.myanglish.keyboard.prefs.InputMode
import uniffi.myanglish_core.Candidate

class CandidateBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    var onCandidateClick: ((Candidate) -> Unit)? = null
    var onModeChipClick: ((InputMode) -> Unit)? = null
    var onThemeClick: (() -> Unit)? = null
    var onEmojiClick: (() -> Unit)? = null
    var onSettingsClick: (() -> Unit)? = null
    var onEmojiSearchCloseClick: (() -> Unit)? = null
    var onEmojiSearchClearClick: (() -> Unit)? = null
    var onEmojiSearchPick: ((String) -> Unit)? = null

    private val brandIcon: ImageView
    private val scrollView: HorizontalScrollView
    private val stripContainer: LinearLayout
    private val actionButtonsRow: LinearLayout
    private val themeBtn: ImageView
    private val emojiBtn: ImageView
    private val settingsBtn: ImageView

    private var activeMode: InputMode = InputMode.MYANGLISH
    private var panelOpen: Boolean = false
    private var currentCandidates: List<Candidate> = emptyList()
    private var showModeChips: Boolean = true
    private var hideMyanglishChip: Boolean = false
    private var showEmojiButton: Boolean = true
    private var emojiSearchActive: Boolean = false
    private var emojiSearchQuery: String = ""
    private var emojiSearchResults: List<Pair<EmojiItem, String>> = emptyList()
    private var palette: KeyboardPalette = KeyboardPalette.resolve(context, KeyboardThemeId.SYSTEM, true)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(6), dp(4), dp(6), dp(4))

        brandIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_brand_symbol)
            setColorFilter(palette.accent)
            contentDescription = context.getString(R.string.app_name)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(4), dp(7), dp(6), dp(7))
            layoutParams = LayoutParams(dp(32), LayoutParams.MATCH_PARENT)
            setOnClickListener {
                if (emojiSearchActive) {
                    onEmojiSearchCloseClick?.invoke()
                } else {
                    onSettingsClick?.invoke()
                }
            }
        }

        scrollView = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        }
        stripContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
        }
        scrollView.addView(stripContainer)

        actionButtonsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        themeBtn = makeIconButton(R.drawable.ic_toolbar_palette, "Themes") { onThemeClick?.invoke() }
        emojiBtn = makeIconButton(R.drawable.ic_toolbar_emoji, "Emoji") { onEmojiClick?.invoke() }
        settingsBtn = makeIconButton(R.drawable.ic_toolbar_settings, "Settings") { onSettingsClick?.invoke() }
        actionButtonsRow.addView(themeBtn)
        actionButtonsRow.addView(emojiBtn)
        actionButtonsRow.addView(settingsBtn)

        addView(brandIcon)
        addView(scrollView)
        addView(actionButtonsRow)
        applyPalette(palette)
        renderIdleToolbar()
    }

    fun setPalette(newPalette: KeyboardPalette) {
        palette = newPalette
        applyPalette(newPalette)
        renderCurrentState()
    }

    private fun applyPalette(p: KeyboardPalette) {
        setBackgroundColor(p.surface)
        brandIcon.setColorFilter(if (emojiSearchActive) p.text else p.accent)
        themeBtn.setColorFilter(p.hint)
        emojiBtn.setColorFilter(if (emojiSearchActive) p.accent else p.hint)
        settingsBtn.setColorFilter(p.hint)
    }

    fun setState(
        mode: InputMode,
        isPanelOpen: Boolean,
        candidates: List<Candidate>,
        showModeChips: Boolean = true,
        hideMyanglishChip: Boolean = false,
        showEmojiButton: Boolean = true,
    ) {
        emojiSearchActive = false
        activeMode = mode
        panelOpen = isPanelOpen
        currentCandidates = candidates
        this.showModeChips = showModeChips
        this.hideMyanglishChip = hideMyanglishChip
        this.showEmojiButton = showEmojiButton
        emojiBtn.visibility = if (showEmojiButton) VISIBLE else GONE
        updateLeftBrandButton()
        renderCurrentState()
    }

    fun setEmojiSearchState(query: String, results: List<Pair<EmojiItem, String>>) {
        emojiSearchActive = true
        emojiSearchQuery = query
        emojiSearchResults = results
        emojiBtn.visibility = VISIBLE
        updateLeftBrandButton()
        applyPalette(palette)
        renderCurrentState()
    }

    private fun updateLeftBrandButton() {
        if (emojiSearchActive) {
            brandIcon.setImageResource(R.drawable.ic_key_arrow_left)
            brandIcon.contentDescription = "Back to emoji picker"
        } else {
            brandIcon.setImageResource(R.drawable.ic_brand_symbol)
            brandIcon.contentDescription = context.getString(R.string.app_name)
        }
    }

    private fun renderCurrentState() {
        when {
            emojiSearchActive -> renderEmojiSearch()
            currentCandidates.isEmpty() -> renderIdleToolbar()
            else -> renderCandidates(currentCandidates)
        }
    }

    private fun renderEmojiSearch() {
        stripContainer.removeAllViews()
        val label = if (emojiSearchQuery.isEmpty()) "🔍 Search…" else "🔍 $emojiSearchQuery ×"
        val queryPill = makePill(text = label, highlighted = emojiSearchQuery.isNotEmpty()) {
            if (emojiSearchQuery.isNotEmpty()) {
                onEmojiSearchClearClick?.invoke()
            }
        }
        stripContainer.addView(queryPill)

        if (emojiSearchResults.isEmpty() && emojiSearchQuery.isNotEmpty()) {
            val emptyHint = makePill(text = "No match", highlighted = false) {}
            stripContainer.addView(emptyHint)
        } else {
            for ((item, emoji) in emojiSearchResults) {
                val chip = TextView(context).apply {
                    text = emoji
                    contentDescription = item.name
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                    gravity = Gravity.CENTER
                    setPadding(dp(8), dp(2), dp(8), dp(2))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(palette.pillBg)
                    }
                    layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(5)
                    }
                    setOnClickListener { onEmojiSearchPick?.invoke(emoji) }
                }
                stripContainer.addView(chip)
            }
        }
        scrollView.scrollTo(0, 0)
    }

    private fun renderIdleToolbar() {
        stripContainer.removeAllViews()
        if (showModeChips) {
            for (m in InputMode.entries) {
                if (hideMyanglishChip && m == InputMode.MYANGLISH) continue
                val selected = m == activeMode && !panelOpen
                val chip = makePill(
                    text = m.displayLabel,
                    highlighted = selected,
                ) { onModeChipClick?.invoke(m) }
                stripContainer.addView(chip)
            }
        }
        scrollView.scrollTo(0, 0)
    }

    private fun renderCandidates(candidates: List<Candidate>) {
        stripContainer.removeAllViews()
        candidates.forEachIndexed { index, cand ->
            val label = if (cand.isEnglish && index > 0) "${cand.text} · EN" else cand.text
            val chip = makePill(
                text = label,
                highlighted = index == 0,
            ) { onCandidateClick?.invoke(cand) }
            stripContainer.addView(chip)
        }
        scrollView.scrollTo(0, 0)
    }

    private fun makePill(text: String, highlighted: Boolean, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(if (highlighted) palette.pillSelectedText else palette.text)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(if (highlighted) palette.pillSelectedBg else palette.pillBg)
            }
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makeIconButton(iconRes: Int, description: String, onClick: () -> Unit): ImageView {
        return ImageView(context).apply {
            setImageResource(iconRes)
            setColorFilter(palette.hint)
            contentDescription = description
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(7), dp(8), dp(7), dp(8))
            layoutParams = LayoutParams(dp(36), LayoutParams.MATCH_PARENT)
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()
}
