package com.myanglish.keyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.myanglish.keyboard.R
import com.myanglish.keyboard.prefs.KeyboardPrefs
import kotlin.math.abs

class EmojiPickerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    var onEmojiSelected: ((String) -> Unit)? = null
    var onBackspaceClick: (() -> Unit)? = null
    var onCloseClick: (() -> Unit)? = null
    var onSearchClick: (() -> Unit)? = null
    var onFeedback: (() -> Unit)? = null

    private sealed interface GridEntry {
        data class Header(val tabIndex: Int, val title: String) : GridEntry
        data class Cell(val item: EmojiItem, val sectionIndex: Int) : GridEntry
    }

    private val prefs = KeyboardPrefs(context)
    private val handler = Handler(Looper.getMainLooper())
    private var backspaceRepeatRunnable: Runnable? = null

    private val recyclerView: RecyclerView
    private val layoutManager: GridLayoutManager
    private val adapter: EmojiGridAdapter
    private val tabScroll: HorizontalScrollView
    private val categoryTabsContainer: LinearLayout
    private val bottomBar: LinearLayout
    private val backBtn: ImageView
    private val searchBtn: ImageView
    private val backspaceBtn: ImageView
    private val categoryTabViews = mutableListOf<ImageView>()

    private var catalogItems: List<EmojiItem> = emptyList()
    private var gridEntries: List<GridEntry> = emptyList()
    private var sectionPositions: MutableMap<Int, Int> = mutableMapOf()
    private var recentItems: List<EmojiItem> = emptyList()
    private var stickyVariants: MutableMap<String, String> = prefs.getStickyEmojiVariants().toMutableMap()
    private var selectedTabIdx = 0
    private var programmaticScroll = false

    private var variantPopup: PopupWindow? = null
    private var popupOptionViews: List<Triple<EmojiItem, String, TextView>> = emptyList()
    private var popupSelectedIndex: Int = -1
    private var popupOpenedTimestampMs: Long = 0L

    private var palette: KeyboardPalette = KeyboardPalette.resolve(context, KeyboardThemeId.SYSTEM, true)

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.surface)
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(KeyboardView.BODY_HEIGHT_DP))

        layoutManager = GridLayoutManager(context, SPAN_COUNT).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    return if (gridEntries.getOrNull(position) is GridEntry.Header) SPAN_COUNT else 1
                }
            }
        }
        adapter = EmojiGridAdapter()

        recyclerView = RecyclerView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            layoutManager = this@EmojiPickerView.layoutManager
            adapter = this@EmojiPickerView.adapter
            setHasFixedSize(true)
            setPadding(dp(4), dp(2), dp(4), dp(2))
            clipToPadding = false
            recycledViewPool.setMaxRecycledViews(VIEW_TYPE_EMOJI, 80)
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
                    if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        programmaticScroll = false
                    }
                }

                override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                    if (programmaticScroll) return
                    val firstPos = this@EmojiPickerView.layoutManager.findFirstVisibleItemPosition()
                    val entry = gridEntries.getOrNull(firstPos) ?: return
                    val tabIdx = when (entry) {
                        is GridEntry.Header -> entry.tabIndex
                        is GridEntry.Cell -> entry.sectionIndex
                    }
                    if (tabIdx != selectedTabIdx) {
                        selectedTabIdx = tabIdx
                        updateCategoryTabStyles()
                    }
                }
            })
        }

        bottomBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(6))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(46))
        }

        backBtn = makeActionButton(R.drawable.ic_key_arrow_left, "Back to keyboard") {
            onCloseClick?.invoke()
        }

        tabScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            }
        }
        categoryTabsContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
        }
        EmojiCategoryTab.entries.forEachIndexed { idx, tab ->
            val icon = ImageView(context).apply {
                setImageResource(tab.iconRes)
                contentDescription = tab.title
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(6), dp(7), dp(6), dp(7))
                layoutParams = LayoutParams(dp(34), LayoutParams.MATCH_PARENT).apply {
                    marginStart = dp(1)
                    marginEnd = dp(1)
                }
                setOnClickListener {
                    onFeedback?.invoke()
                    scrollToCategory(idx)
                }
            }
            categoryTabViews.add(icon)
            categoryTabsContainer.addView(icon)
        }
        tabScroll.addView(categoryTabsContainer)

        searchBtn = makeActionButton(R.drawable.ic_key_search, "Search emoji") {
            onSearchClick?.invoke()
        }

        backspaceBtn = makeRepeatingBackspaceButton()

        bottomBar.addView(backBtn)
        bottomBar.addView(tabScroll)
        bottomBar.addView(searchBtn)
        bottomBar.addView(backspaceBtn)

        addView(recyclerView)
        addView(bottomBar)

        updateBottomBarStyles()
        loadCatalog()
    }

    fun getSupportedCatalog(): List<EmojiItem> = catalogItems

    fun getResolvedDisplayList(items: List<EmojiItem>): List<Pair<EmojiItem, String>> =
        items.map { it to (stickyVariants[it.base] ?: it.base) }

    fun recordSelectionFromOutside(emoji: String) {
        prefs.recordRecentEmoji(emoji)
        refreshRecentsOnly()
    }

    fun setPalette(newPalette: KeyboardPalette) {
        palette = newPalette
        setBackgroundColor(palette.surface)
        updateBottomBarStyles()
        adapter.notifyDataSetChanged()
    }

    fun onShown() {
        stickyVariants = prefs.getStickyEmojiVariants().toMutableMap()
        refreshRecentsOnly()
    }

    private fun loadCatalog() {
        val initial = EmojiCatalog.getImmediateOrPreload(context) { loaded ->
            catalogItems = loaded
            rebuildGridEntries()
        }
        catalogItems = initial
        rebuildGridEntries()
    }

    private fun refreshRecentsOnly() {
        if (catalogItems.isEmpty()) return
        rebuildGridEntries()
    }

    private fun rebuildGridEntries() {
        val byBase = catalogItems.associateBy { it.base }
        val storedRecents = prefs.getRecentEmojis()
        val recentStrings = if (storedRecents.isNotEmpty()) {
            storedRecents
        } else {
            EmojiCatalog.defaultStarterRecents()
        }
        recentItems = recentStrings.mapNotNull { recent ->
            val direct = byBase[recent]
            if (direct != null) {
                direct
            } else {
                // Keep skin-toned or custom sequences if renderable by system font
                val parent = catalogItems.firstOrNull { recent in it.skinVariants }
                if (parent != null) {
                    parent.copy(base = recent, skinVariants = parent.skinVariants)
                } else if (EmojiCatalog.isRenderable(recent)) {
                    EmojiItem(-1, recent, recent, recent)
                } else {
                    null
                }
            }
        }

        val entries = ArrayList<GridEntry>(catalogItems.size + 40)
        val sections = mutableMapOf<Int, Int>()

        val grouped = catalogItems.groupBy { it.groupIndex }
        EmojiCategoryTab.entries.forEachIndexed { tabIdx, tab ->
            val itemsForTab = if (tab == EmojiCategoryTab.RECENTS) {
                recentItems
            } else {
                grouped[tab.groupIndex].orEmpty()
            }
            if (itemsForTab.isNotEmpty()) {
                sections[tabIdx] = entries.size
                entries.add(GridEntry.Header(tabIdx, tab.title))
                for (item in itemsForTab) {
                    entries.add(GridEntry.Cell(item, tabIdx))
                }
            }
        }

        gridEntries = entries
        sectionPositions = sections
        adapter.notifyDataSetChanged()
    }

    private fun scrollToCategory(tabIdx: Int) {
        val pos = sectionPositions[tabIdx] ?: return
        selectedTabIdx = tabIdx
        updateCategoryTabStyles()
        programmaticScroll = true
        layoutManager.scrollToPositionWithOffset(pos, 0)
    }

    private fun updateBottomBarStyles() {
        backBtn.setColorFilter(palette.text)
        backBtn.background = roundedBg(palette.pillBg, 10)
        searchBtn.setColorFilter(palette.text)
        searchBtn.background = roundedBg(palette.pillBg, 10)
        backspaceBtn.setColorFilter(palette.text)
        backspaceBtn.background = roundedBg(palette.pillBg, 10)
        updateCategoryTabStyles()
    }

    private fun updateCategoryTabStyles() {
        categoryTabViews.forEachIndexed { idx, view ->
            val selected = idx == selectedTabIdx
            view.setColorFilter(if (selected) palette.accent else palette.hint)
            view.background = roundedBg(
                color = if (selected) palette.pillSelectedBg else Color.TRANSPARENT,
                cornerDp = 10,
            )
            if (selected) {
                tabScroll.post {
                    val targetX = (view.left - (tabScroll.width - view.width) / 2).coerceAtLeast(0)
                    tabScroll.smoothScrollTo(targetX, 0)
                }
            }
        }
    }

    private fun commitChosenEmoji(item: EmojiItem, chosen: String, updateSticky: Boolean) {
        dismissVariantPopup()
        if (updateSticky && item.groupIndex >= 0 && item.skinVariants.isNotEmpty()) {
            stickyVariants[item.base] = chosen
            prefs.setStickyEmojiVariant(item.base, chosen)
        }
        prefs.recordRecentEmoji(chosen)
        onFeedback?.invoke()
        onEmojiSelected?.invoke(chosen)
        refreshRecentsOnly()
    }

    private fun showVariantPopup(anchor: EmojiCellView, item: EmojiItem): Boolean {
        if (item.skinVariants.isEmpty() || anchor.windowToken == null) return false
        dismissVariantPopup()

        val options = listOf(item.base) + item.skinVariants
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(palette.popupBg)
            }
            elevation = dp(4).toFloat()
        }

        val created = options.map { variant ->
            val tv = TextView(context).apply {
                text = variant
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                background = roundedBg(Color.TRANSPARENT, 8)
                setOnClickListener {
                    commitChosenEmoji(item, variant, updateSticky = true)
                }
            }
            row.addView(tv)
            Triple(item, variant, tv)
        }

        row.measure(
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        val pw = row.measuredWidth
        val ph = row.measuredHeight
        val popup = PopupWindow(row, pw, ph, false).apply {
            isOutsideTouchable = true
            isClippingEnabled = true
            setOnDismissListener {
                popupOptionViews = emptyList()
                popupSelectedIndex = -1
            }
        }

        val loc = IntArray(2)
        anchor.getLocationInWindow(loc)
        val pickerLoc = IntArray(2)
        getLocationInWindow(pickerLoc)
        val minX = pickerLoc[0] + dp(4)
        val maxX = (pickerLoc[0] + width - pw - dp(4)).coerceAtLeast(minX)
        val x = (loc[0] + anchor.width / 2 - pw / 2).coerceIn(minX, maxX)
        val y = (loc[1] - ph - dp(6)).coerceAtLeast(dp(4))

        variantPopup = popup
        popupOptionViews = created
        popupSelectedIndex = -1
        popupOpenedTimestampMs = System.currentTimeMillis()
        popup.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y)
        return true
    }

    private fun updatePopupDragSelection(rawX: Float, rawY: Float) {
        if (popupOptionViews.isEmpty()) return
        val loc = IntArray(2)
        val container = popupOptionViews.first().third.parent as? View ?: return
        container.getLocationOnScreen(loc)
        val inVerticalBand = rawY >= loc[1] - dp(16) && rawY <= loc[1] + container.height + dp(20)
        if (!inVerticalBand) {
            if (popupSelectedIndex != -1) {
                popupSelectedIndex = -1
                highlightPopupIndex(-1)
            }
            return
        }

        var bestIdx = -1
        var bestDist = Float.MAX_VALUE
        popupOptionViews.forEachIndexed { idx, (_, _, view) ->
            view.getLocationOnScreen(loc)
            val cx = loc[0] + view.width / 2f
            val dist = abs(rawX - cx)
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = idx
            }
        }
        if (bestIdx != popupSelectedIndex) {
            popupSelectedIndex = bestIdx
            highlightPopupIndex(bestIdx)
        }
    }

    private fun highlightPopupIndex(activeIdx: Int) {
        popupOptionViews.forEachIndexed { idx, (_, _, tv) ->
            (tv.background as? GradientDrawable)?.setColor(
                if (idx == activeIdx) palette.keyPressed else Color.TRANSPARENT,
            )
        }
    }

    private fun releasePopupDragSelection() {
        val chosen = popupOptionViews.getOrNull(popupSelectedIndex)
        if (chosen != null) {
            commitChosenEmoji(chosen.first, chosen.second, updateSticky = true)
        }
        // If user did not drag into the popup, keep it open so they can tap any variant directly.
    }

    private fun dismissVariantPopup() {
        variantPopup?.dismiss()
        variantPopup = null
        popupOptionViews = emptyList()
        popupSelectedIndex = -1
    }

    private fun makeActionButton(iconRes: Int, description: String, onClick: () -> Unit): ImageView {
        return ImageView(context).apply {
            setImageResource(iconRes)
            contentDescription = description
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LayoutParams(dp(38), LayoutParams.MATCH_PARENT).apply {
                marginEnd = dp(3)
            }
            setOnClickListener {
                onFeedback?.invoke()
                onClick()
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun makeRepeatingBackspaceButton(): ImageView {
        return ImageView(context).apply {
            setImageResource(R.drawable.ic_key_backspace)
            contentDescription = "Delete"
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LayoutParams(dp(40), LayoutParams.MATCH_PARENT)
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        onFeedback?.invoke()
                        onBackspaceClick?.invoke()
                        startBackspaceRepeat()
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        stopBackspaceRepeat()
                        true
                    }
                    else -> false
                }
            }
        }
    }

    private fun startBackspaceRepeat() {
        stopBackspaceRepeat()
        val runnable = object : Runnable {
            override fun run() {
                onFeedback?.invoke()
                onBackspaceClick?.invoke()
                handler.postDelayed(this, BACKSPACE_REPEAT_MS)
            }
        }
        backspaceRepeatRunnable = runnable
        handler.postDelayed(runnable, BACKSPACE_REPEAT_INITIAL_DELAY_MS)
    }

    private fun stopBackspaceRepeat() {
        backspaceRepeatRunnable?.let { handler.removeCallbacks(it) }
        backspaceRepeatRunnable = null
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopBackspaceRepeat()
        dismissVariantPopup()
    }

    private inner class EmojiGridAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemCount(): Int = gridEntries.size

        override fun getItemViewType(position: Int): Int =
            when (gridEntries[position]) {
                is GridEntry.Header -> VIEW_TYPE_HEADER
                is GridEntry.Cell -> VIEW_TYPE_EMOJI
            }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            return if (viewType == VIEW_TYPE_HEADER) {
                val tv = TextView(parent.context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPadding(dp(8), dp(6), dp(8), dp(3))
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    )
                }
                HeaderHolder(tv)
            } else {
                val cellSize = (parent.measuredWidth - dp(8)).let { w ->
                    if (w > 0) w / SPAN_COUNT else dp(42)
                }
                val cell = EmojiCellView(parent.context).apply {
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        cellSize.coerceIn(dp(36), dp(48)),
                    )
                    onTap = { item, displayed ->
                        commitChosenEmoji(item, displayed, updateSticky = false)
                    }
                    onLongPressStart = { view, item ->
                        onFeedback?.invoke()
                        showVariantPopup(view, item)
                    }
                    onDragMovePopup = { rx, ry ->
                        updatePopupDragSelection(rx, ry)
                    }
                    onDragReleasePopup = {
                        releasePopupDragSelection()
                    }
                }
                EmojiHolder(cell)
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val entry = gridEntries[position]) {
                is GridEntry.Header -> (holder as HeaderHolder).bind(entry.title, palette)
                is GridEntry.Cell -> {
                    val resolved = stickyVariants[entry.item.base] ?: entry.item.base
                    (holder as EmojiHolder).bind(entry.item, resolved, palette)
                }
            }
        }
    }

    private class HeaderHolder(private val tv: TextView) : RecyclerView.ViewHolder(tv) {
        fun bind(title: String, palette: KeyboardPalette) {
            tv.text = title
            tv.setTextColor(palette.hint)
        }
    }

    private class EmojiHolder(private val cell: EmojiCellView) : RecyclerView.ViewHolder(cell) {
        fun bind(item: EmojiItem, resolved: String, palette: KeyboardPalette) {
            cell.bind(item, resolved, palette)
        }
    }

    private fun roundedBg(color: Int, cornerDp: Int): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(cornerDp).toFloat()
            setColor(color)
        }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    companion object {
        private const val SPAN_COUNT = 8
        private const val VIEW_TYPE_HEADER = 0
        private const val VIEW_TYPE_EMOJI = 1
        private const val BACKSPACE_REPEAT_INITIAL_DELAY_MS = 380L
        private const val BACKSPACE_REPEAT_MS = 65L
    }
}
