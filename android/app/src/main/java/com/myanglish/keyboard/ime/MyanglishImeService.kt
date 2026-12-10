package com.myanglish.keyboard.ime

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.SystemClock
import android.text.InputType
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.LinearLayout
import com.google.android.material.color.DynamicColors
import com.myanglish.keyboard.R
import com.myanglish.keyboard.prefs.InputMode
import com.myanglish.keyboard.prefs.KeyboardPrefs
import com.myanglish.keyboard.ui.SettingsActivity
import uniffi.myanglish_core.Candidate

class MyanglishImeService : InputMethodService() {

    private lateinit var prefs: KeyboardPrefs
    private lateinit var session: MyanglishSession
    private lateinit var audioManager: AudioManager

    private var rootContainer: LinearLayout? = null
    private var candidateBar: CandidateBarView? = null
    private var keyboardView: KeyboardView? = null
    private var emojiPicker: EmojiPickerView? = null
    private var themePicker: ThemePickerView? = null
    private var dynamicThemeContext: Context? = null

    private var currentLayer: KeyboardLayer = KeyboardLayer.ALPHA
    private var currentFieldConfig: InputFieldConfig = InputFieldConfig.TEXT
    private var suppressModePersistence: Boolean = false
    private var latestCandidates: List<Candidate> = emptyList()
    private var enterActionKind: EnterActionKind = EnterActionKind.RETURN
    private var lastOwnEditUptimeMs: Long = 0L
    private var emojiSearchQuery: String = ""
    private var emojiSearchUseMyanmar: Boolean = false
    private var emojiSearchShifted: Boolean = false
    private var trackedSelStart: Int = -1
    private var trackedSelEnd: Int = -1

    private val textTarget = object : TextTarget {
        private val ic: InputConnection?
            get() = currentInputConnection

        private fun collapseTrackedSelection() {
            val pos = minOf(trackedSelStart, trackedSelEnd)
            if (pos >= 0) {
                trackedSelStart = pos
                trackedSelEnd = pos
            } else {
                trackedSelStart = -1
                trackedSelEnd = -1
            }
        }

        override fun getTextBeforeCursor(n: Int): String =
            ic?.getTextBeforeCursor(n, 0)?.toString().orEmpty()

        override fun setComposingText(text: String) {
            lastOwnEditUptimeMs = SystemClock.uptimeMillis()
            collapseTrackedSelection()
            ic?.setComposingText(text, 1)
        }

        override fun commitText(text: String) {
            lastOwnEditUptimeMs = SystemClock.uptimeMillis()
            collapseTrackedSelection()
            ic?.commitText(text, 1)
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int) {
            lastOwnEditUptimeMs = SystemClock.uptimeMillis()
            collapseTrackedSelection()
            ic?.deleteSurroundingText(beforeLength, afterLength)
        }

        override fun finishComposingText() {
            lastOwnEditUptimeMs = SystemClock.uptimeMillis()
            collapseTrackedSelection()
            ic?.finishComposingText()
        }

        override fun hasSelection(): Boolean {
            if (!ic?.getSelectedText(0).isNullOrEmpty()) return true
            return trackedSelStart >= 0 && trackedSelEnd >= 0 && trackedSelStart != trackedSelEnd
        }

        override fun deleteSelection() {
            lastOwnEditUptimeMs = SystemClock.uptimeMillis()
            val hasSelectedText = !ic?.getSelectedText(0).isNullOrEmpty()
            collapseTrackedSelection()
            if (hasSelectedText) {
                ic?.commitText("", 1)
            } else {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            }
        }

        override fun sendEnterAction() {
            val info = currentInputEditorInfo
            val imeOptions = info?.imeOptions ?: 0
            val action = imeOptions and EditorInfo.IME_MASK_ACTION
            val noEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
            val multiline = (info?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0

            if (!noEnterAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                val handled = ic?.performEditorAction(action) == true
                if (!handled) {
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
                }
            } else if (!multiline) {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            } else {
                lastOwnEditUptimeMs = SystemClock.uptimeMillis()
                ic?.commitText("\n", 1)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = KeyboardPrefs(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        val engine = EngineHolder.get(this)
        session = MyanglishSession(
            engine = engine,
            onCandidatesChanged = { cands ->
                latestCandidates = cands
                updateCandidateBarState(cands)
            },
            onModeChanged = { newMode ->
                if (!suppressModePersistence && currentFieldConfig.persistModeChanges) {
                    prefs.lastInputMode = newMode
                }
                if (currentLayer == KeyboardLayer.EMOJI || currentLayer == KeyboardLayer.THEME) {
                    currentLayer = currentFieldConfig.baseLayer
                }
                refreshKeyboardUi()
            },
            onShiftChanged = { shifted ->
                keyboardView?.updateShift(shifted, session.capsLock)
            },
        )
        session.setMode(prefs.lastInputMode, null)
    }

    override fun onCreateInputView(): View {
        val baseThemed = ContextThemeWrapper(this, R.style.Theme_MyanglishKeyboard)
        val dynamicContext = DynamicColors.wrapContextIfAvailable(baseThemed)
        dynamicThemeContext = dynamicContext

        val root = LinearLayout(dynamicContext).apply {
            orientation = LinearLayout.VERTICAL
        }

        val bar = CandidateBarView(dynamicContext).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(dynamicContext, 44),
            )
            onCandidateClick = { cand ->
                triggerFeedback()
                session.selectCandidate(cand, textTarget)
            }
            onModeChipClick = { mode ->
                triggerFeedback()
                emojiSearchQuery = ""
                currentLayer = currentFieldConfig.baseLayer
                session.setMode(mode, textTarget)
                refreshKeyboardUi()
            }
            onThemeClick = {
                triggerFeedback()
                emojiSearchQuery = ""
                currentLayer = if (currentLayer == KeyboardLayer.THEME) {
                    currentFieldConfig.baseLayer
                } else {
                    KeyboardLayer.THEME
                }
                refreshKeyboardUi()
            }
            onEmojiClick = {
                triggerFeedback()
                emojiSearchQuery = ""
                currentLayer = if (currentLayer == KeyboardLayer.EMOJI) {
                    currentFieldConfig.baseLayer
                } else {
                    KeyboardLayer.EMOJI
                }
                refreshKeyboardUi()
            }
            onEmojiSearchCloseClick = {
                triggerFeedback()
                emojiSearchQuery = ""
                currentLayer = KeyboardLayer.EMOJI
                refreshKeyboardUi()
            }
            onEmojiSearchClearClick = {
                triggerFeedback()
                emojiSearchQuery = ""
                refreshKeyboardUi()
            }
            onEmojiSearchPick = { em ->
                triggerFeedback()
                session.commitEmoji(em, textTarget)
                emojiPicker?.recordSelectionFromOutside(em)
            }
            onSettingsClick = {
                triggerFeedback()
                val intent = Intent(this@MyanglishImeService, SettingsActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
        }

        val kv = KeyboardView(dynamicContext).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            onFeedback = { triggerFeedback() }
            onKeyPress = { spec, output -> handleKey(spec, output) }
        }

        val emoji = EmojiPickerView(dynamicContext).apply {
            visibility = View.GONE
            onFeedback = { triggerFeedback() }
            onEmojiSelected = { em ->
                session.commitEmoji(em, textTarget)
            }
            onBackspaceClick = {
                session.handleBackspace(textTarget)
            }
            onSearchClick = {
                emojiSearchQuery = ""
                emojiSearchUseMyanmar = false
                emojiSearchShifted = false
                currentLayer = KeyboardLayer.EMOJI_SEARCH
                refreshKeyboardUi()
            }
            onCloseClick = {
                currentLayer = currentFieldConfig.baseLayer
                refreshKeyboardUi()
            }
        }

        val themes = ThemePickerView(dynamicContext).apply {
            visibility = View.GONE
            onThemeSelected = { id ->
                triggerFeedback()
                prefs.themeId = id
                refreshKeyboardUi()
            }
            onToggleKeyBorders = { enabled ->
                triggerFeedback()
                prefs.showKeyBorders = enabled
                refreshKeyboardUi()
            }
            onCloseClick = {
                triggerFeedback()
                currentLayer = currentFieldConfig.baseLayer
                refreshKeyboardUi()
            }
        }

        root.addView(bar)
        root.addView(kv)
        root.addView(emoji)
        root.addView(themes)

        rootContainer = root
        candidateBar = bar
        keyboardView = kv
        emojiPicker = emoji
        themePicker = themes

        refreshKeyboardUi()
        return root
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        trackedSelStart = attribute?.initialSelStart ?: -1
        trackedSelEnd = attribute?.initialSelEnd ?: -1
        applyFieldConfig(attribute)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        trackedSelStart = info?.initialSelStart ?: -1
        trackedSelEnd = info?.initialSelEnd ?: -1
        dynamicThemeContext = DynamicColors.wrapContextIfAvailable(
            ContextThemeWrapper(this, R.style.Theme_MyanglishKeyboard),
        )
        val nextConfig = InputFieldConfig.fromEditorInfo(info)
        if (nextConfig != currentFieldConfig) {
            applyFieldConfig(info)
        } else {
            enterActionKind = resolveEnterActionKind(info)
        }
        emojiSearchQuery = ""
        currentLayer = currentFieldConfig.baseLayer
        refreshKeyboardUi()
    }

    private fun applyFieldConfig(info: EditorInfo?) {
        val nextConfig = InputFieldConfig.fromEditorInfo(info)
        currentFieldConfig = nextConfig
        enterActionKind = resolveEnterActionKind(info)
        suppressModePersistence = true
        try {
            session.setAllowMyanglish(nextConfig.allowMyanglish, null)
            val targetMode = nextConfig.defaultMode ?: prefs.lastInputMode
            session.setMode(targetMode, null)
        } finally {
            suppressModePersistence = false
        }
        session.onStartInput(nextConfig.autoCapitalize)
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        trackedSelStart = newSelStart
        trackedSelEnd = newSelEnd
        if (newSelStart == oldSelStart && newSelEnd == oldSelEnd) return

        // Ignore async selection echoes caused by our own composing/commit edits.
        val isOwnComposingSpan = newSelStart == newSelEnd &&
            candidatesStart >= 0 &&
            newSelStart in candidatesStart..candidatesEnd &&
            session.currentComposingText().isNotEmpty()
        if (isOwnComposingSpan) return

        val recentOwnEdit = (SystemClock.uptimeMillis() - lastOwnEditUptimeMs) < 180L && newSelStart == newSelEnd
        if (recentOwnEdit) {
            val composing = session.currentComposingText()
            if (composing.isEmpty() || textTarget.getTextBeforeCursor(composing.length + 2).endsWith(composing)) {
                return
            }
        }

        session.onCursorMovedOutsideOurEdit()
    }

    override fun onFinishInput() {
        super.onFinishInput()
        trackedSelStart = -1
        trackedSelEnd = -1
        session.onCursorMovedOutsideOurEdit()
    }

    private fun handleKey(spec: KeySpec, output: String) {
        if (currentLayer == KeyboardLayer.EMOJI_SEARCH) {
            handleEmojiSearchKey(spec, output)
            return
        }
        when (spec.action) {
            KeyAction.CHAR -> session.handleCharacter(output, textTarget)
            KeyAction.SHIFT -> session.toggleShift()
            KeyAction.BACKSPACE -> session.handleBackspace(textTarget)
            KeyAction.ENTER -> session.handleEnter(textTarget)
            KeyAction.SPACE -> session.handleSpace(textTarget)
            KeyAction.MODE_SWITCH -> {
                currentLayer = currentFieldConfig.baseLayer
                session.cycleMode(textTarget)
            }
            KeyAction.SYMBOLS -> {
                currentLayer = if (currentLayer == KeyboardLayer.ALPHA) {
                    KeyboardLayer.SYMBOLS_1
                } else {
                    KeyboardLayer.ALPHA
                }
                refreshKeyboardUi()
            }
            KeyAction.SYMBOLS_ALT -> {
                currentLayer = if (currentLayer == KeyboardLayer.SYMBOLS_2) {
                    KeyboardLayer.SYMBOLS_1
                } else {
                    KeyboardLayer.SYMBOLS_2
                }
                refreshKeyboardUi()
            }
            KeyAction.TOGGLE_DIGIT_SCRIPT -> {
                prefs.burmeseDigitsInSymbols = !prefs.burmeseDigitsInSymbols
                refreshKeyboardUi()
            }
            KeyAction.EMOJI -> {
                currentLayer = KeyboardLayer.EMOJI
                refreshKeyboardUi()
            }
            KeyAction.NONE -> Unit
        }
    }

    private fun updateCandidateBarState(candidates: List<Candidate>) {
        val panelOpen = currentLayer == KeyboardLayer.EMOJI || currentLayer == KeyboardLayer.THEME
        candidateBar?.setState(
            mode = session.mode,
            isPanelOpen = panelOpen,
            candidates = candidates,
            showModeChips = currentFieldConfig.showModeChips,
            hideMyanglishChip = currentFieldConfig.hideMyanglishChip,
            showEmojiButton = currentFieldConfig.showEmojiButton,
        )
    }

    private fun refreshKeyboardUi() {
        val ctx = dynamicThemeContext ?: this
        val palette = KeyboardPalette.resolve(ctx, prefs.themeId, prefs.showKeyBorders)
        rootContainer?.setBackgroundColor(palette.surface)
        candidateBar?.setPalette(palette)
        keyboardView?.setPalette(palette)
        emojiPicker?.setPalette(palette)

        val isEmoji = currentLayer == KeyboardLayer.EMOJI
        val isEmojiSearch = currentLayer == KeyboardLayer.EMOJI_SEARCH
        val isTheme = currentLayer == KeyboardLayer.THEME
        if (isEmojiSearch) {
            val catalog = emojiPicker?.getSupportedCatalog().orEmpty()
            val matches = if (emojiSearchQuery.isBlank()) {
                catalog.take(18)
            } else {
                EmojiCatalog.search(catalog, emojiSearchQuery)
            }
            val resolved = emojiPicker?.getResolvedDisplayList(matches).orEmpty()
            candidateBar?.setEmojiSearchState(emojiSearchQuery, resolved)
        } else {
            updateCandidateBarState(latestCandidates)
        }

        when {
            isEmoji -> {
                keyboardView?.visibility = View.GONE
                themePicker?.visibility = View.GONE
                emojiPicker?.visibility = View.VISIBLE
                emojiPicker?.onShown()
            }
            isTheme -> {
                keyboardView?.visibility = View.GONE
                emojiPicker?.visibility = View.GONE
                themePicker?.visibility = View.VISIBLE
                themePicker?.bind(ctx, prefs.themeId, prefs.showKeyBorders, palette)
            }
            isEmojiSearch -> {
                emojiPicker?.visibility = View.GONE
                themePicker?.visibility = View.GONE
                keyboardView?.visibility = View.VISIBLE
                val searchMode = if (emojiSearchUseMyanmar) InputMode.MYANMAR_DIRECT else InputMode.ENGLISH
                val rows = KeyboardLayouts.buildRows(
                    mode = searchMode,
                    layer = KeyboardLayer.ALPHA,
                    burmeseDigitsInSymbols = prefs.burmeseDigitsInSymbols,
                )
                keyboardView?.setKeyboardState(
                    mode = searchMode,
                    newRows = rows,
                    isShifted = emojiSearchShifted,
                    isCapsLock = false,
                    enterAction = EnterActionKind.DONE,
                )
            }
            else -> {
                emojiPicker?.visibility = View.GONE
                themePicker?.visibility = View.GONE
                keyboardView?.visibility = View.VISIBLE
                val rows = KeyboardLayouts.buildRows(
                    mode = session.mode,
                    layer = currentLayer,
                    burmeseDigitsInSymbols = prefs.burmeseDigitsInSymbols,
                    fieldConfig = currentFieldConfig,
                )
                keyboardView?.setKeyboardState(
                    mode = session.mode,
                    newRows = rows,
                    isShifted = session.shifted,
                    isCapsLock = session.capsLock,
                    enterAction = enterActionKind,
                    hidePreviewPopup = currentFieldConfig.hideKeyPreview,
                )
            }
        }
    }

    private fun handleEmojiSearchKey(spec: KeySpec, output: String) {
        when (spec.action) {
            KeyAction.CHAR -> {
                emojiSearchQuery += output.lowercase()
                emojiSearchShifted = false
                refreshKeyboardUi()
            }
            KeyAction.SPACE -> {
                emojiSearchQuery += " "
                refreshKeyboardUi()
            }
            KeyAction.BACKSPACE -> {
                if (emojiSearchQuery.isNotEmpty()) {
                    val drop = GraphemeUtils.lastClusterLength(emojiSearchQuery)
                    emojiSearchQuery = emojiSearchQuery.dropLast(drop)
                } else {
                    currentLayer = KeyboardLayer.EMOJI
                }
                refreshKeyboardUi()
            }
            KeyAction.SHIFT -> {
                emojiSearchShifted = !emojiSearchShifted
                refreshKeyboardUi()
            }
            KeyAction.MODE_SWITCH -> {
                emojiSearchUseMyanmar = !emojiSearchUseMyanmar
                refreshKeyboardUi()
            }
            KeyAction.EMOJI -> {
                emojiSearchQuery = ""
                currentLayer = KeyboardLayer.EMOJI
                refreshKeyboardUi()
            }
            KeyAction.ENTER -> {
                emojiSearchQuery = ""
                currentLayer = currentFieldConfig.baseLayer
                refreshKeyboardUi()
            }
            KeyAction.SYMBOLS, KeyAction.SYMBOLS_ALT, KeyAction.TOGGLE_DIGIT_SCRIPT, KeyAction.NONE -> {
                // Keep alpha layout active while typing an emoji search query
            }
        }
    }

    private fun resolveEnterActionKind(info: EditorInfo?): EnterActionKind {
        val imeOptions = info?.imeOptions ?: 0
        if ((imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) {
            return EnterActionKind.RETURN
        }
        return when (imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEARCH -> EnterActionKind.SEARCH
            EditorInfo.IME_ACTION_GO -> EnterActionKind.GO
            EditorInfo.IME_ACTION_NEXT -> EnterActionKind.NEXT
            EditorInfo.IME_ACTION_DONE -> EnterActionKind.DONE
            EditorInfo.IME_ACTION_SEND -> EnterActionKind.SEND
            else -> EnterActionKind.RETURN
        }
    }

    private fun triggerFeedback() {
        if (prefs.hapticFeedback) {
            keyboardView?.performHapticFeedback(
                HapticFeedbackConstants.KEYBOARD_TAP,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING,
            )
        }
        if (prefs.soundFeedback) {
            audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.5f)
        }
    }

    private fun dp(ctx: Context, value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), ctx.resources.displayMetrics).toInt()
}
