package com.myanglish.keyboard.ime

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.myanglish.keyboard.R

class EmojiPickerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    var onEmojiSelected: ((String) -> Unit)? = null
    var onBackspaceClick: (() -> Unit)? = null
    var onCloseClick: (() -> Unit)? = null

    private data class EmojiCategory(val tab: String, val emojis: List<String>)

    private val categories = listOf(
        EmojiCategory(
            "😊",
            listOf(
                "😀", "😃", "😄", "😁", "😅", "😂", "🤣", "😊",
                "😇", "🙂", "😉", "😍", "🥰", "😘", "😋", "😜",
                "🤗", "🤔", "😴", "😌", "😔", "😢", "😭", "😤",
                "🥺", "😳", "🤯", "🥳", "😎", "🤩", "🙏", "❤️",
            ),
        ),
        EmojiCategory(
            "👍",
            listOf(
                "👍", "👎", "👌", "✌️", "🤞", "🤟", "🤙", "👏",
                "🙌", "🤝", "🙏", "💪", "🫶", "❤️‍🔥", "💕", "💖",
                "💯", "🔥", "✨", "⭐", "🎉", "🎊", "💐", "🌹",
            ),
        ),
        EmojiCategory(
            "🍜",
            listOf(
                "🍜", "🍲", "🍛", "🍚", "🍗", "🍤", "🥟", "🍔",
                "🍕", "🍞", "🥐", "🍰", "☕", "🍵", "🧋", "🥤",
                "🍺", "🍉", "🥭", "🍌", "🍓", "🍫", "🍬", "🍿",
            ),
        ),
        EmojiCategory(
            "🚗",
            listOf(
                "🏠", "🏢", "🏫", "🏥", "🛵", "🚗", "🚌", "✈️",
                "📱", "💻", "🎧", "📷", "🎵", "🎬", "⚽", "🎮",
                "☀️", "🌙", "🌧️", "🌈", "🇲🇲", "✅", "❌", "⚡",
            ),
        ),
    )

    private val grid: GridLayout
    private val tabRow: LinearLayout
    private var selectedCategory = 0

    private var palette: KeyboardPalette = KeyboardPalette.resolve(context, KeyboardThemeId.SYSTEM, true)

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.surface)
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(KeyboardView.BODY_HEIGHT_DP))

        val scroll = ScrollView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        grid = GridLayout(context).apply {
            columnCount = 8
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        scroll.addView(grid)

        tabRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(6))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(46))
        }

        addView(scroll)
        addView(tabRow)
        renderTabs()
        renderCategory(0)
    }

    fun setPalette(newPalette: KeyboardPalette) {
        palette = newPalette
        setBackgroundColor(palette.surface)
        renderTabs()
    }

    private fun renderTabs() {
        tabRow.removeAllViews()
        tabRow.addView(makeActionIconTab(R.drawable.ic_key_arrow_left, "Back") { onCloseClick?.invoke() })
        categories.forEachIndexed { idx, cat ->
            tabRow.addView(
                makeTabButton(cat.tab, idx == selectedCategory) {
                    selectedCategory = idx
                    renderTabs()
                    renderCategory(idx)
                },
            )
        }
        tabRow.addView(makeActionIconTab(R.drawable.ic_key_backspace, "Delete") { onBackspaceClick?.invoke() })
    }

    private fun renderCategory(idx: Int) {
        grid.removeAllViews()
        for (emoji in categories[idx].emojis) {
            val tv = TextView(context).apply {
                text = emoji
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                setPadding(dp(4), dp(6), dp(4), dp(6))
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                }
                setOnClickListener { onEmojiSelected?.invoke(emoji) }
            }
            grid.addView(tv)
        }
    }

    private fun makeTabButton(label: String, selected: Boolean, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(if (selected) palette.pillSelectedBg else Color.TRANSPARENT)
            }
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makeActionIconTab(iconRes: Int, description: String, onClick: () -> Unit): ImageView {
        return ImageView(context).apply {
            setImageResource(iconRes)
            setColorFilter(palette.text)
            contentDescription = description
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(palette.pillBg)
            }
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1.3f).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()
}
