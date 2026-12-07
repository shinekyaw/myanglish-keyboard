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
    private var latestCandidates: List<Candidate> = emptyList()
    private var enterActionKind: EnterActionKind = EnterActionKind.RETURN
    private var lastOwnEditUptimeMs: Long = 0L

    private val textTarget = object : TextTarget {
        private val ic: InputConnection?
            get() = currentInputConnection

        override fun getTextBeforeCursor(n: Int): String =
            ic?.getTextBeforeCursor(n, 0)?.toString().orEmpty()

        override fun setComposingText(text: String) {
            lastOwnEditUptimeMs = SystemClock.uptimeMillis()
            ic?.setComposingText(text, 1)
        }

        override fun commitText(text: String) {
            lastOwnEditUptimeMs = SystemClock.uptimeMillis()
            ic?.commitText(text, 1)
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int) {
            lastOwnEditUptimeMs = SystemClock.uptimeMillis()
            ic?.deleteSurroundingText(beforeLength, afterLength)
        }

        override fun finishComposingText() {
            lastOwnEditUptimeMs = SystemClock.uptimeMillis()
            ic?.finishComposingText()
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
                val panelOpen = currentLayer == KeyboardLayer.EMOJI || currentLayer == KeyboardLayer.THEME
                candidateBar?.setState(session.mode, panelOpen, cands)
            },
            onModeChanged = { newMode ->
                prefs.lastInputMode = newMode
                if (currentLayer == KeyboardLayer.EMOJI || currentLayer == KeyboardLayer.THEME) {
                    currentLayer = KeyboardLayer.ALPHA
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
                currentLayer = KeyboardLayer.ALPHA
                session.setMode(mode, textTarget)
                refreshKeyboardUi()
            }
            onThemeClick = {
                triggerFeedback()
                currentLayer = if (currentLayer == KeyboardLayer.THEME) {
                    KeyboardLayer.ALPHA
                } else {
                    KeyboardLayer.THEME
                }
                refreshKeyboardUi()
            }
            onEmojiClick = {
                triggerFeedback()
                currentLayer = if (currentLayer == KeyboardLayer.EMOJI) {
                    KeyboardLayer.ALPHA
                } else {
                    KeyboardLayer.EMOJI
                }
                refreshKeyboardUi()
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
            onEmojiSelected = { em ->
                triggerFeedback()
                session.commitEmoji(em, textTarget)
            }
            onBackspaceClick = {
                triggerFeedback()
                session.handleBackspace(textTarget)
            }
            onCloseClick = {
                triggerFeedback()
                currentLayer = KeyboardLayer.ALPHA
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
                currentLayer = KeyboardLayer.ALPHA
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
        enterActionKind = resolveEnterActionKind(attribute)
        val caps = attribute?.let {
            (it.inputType and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) != 0 ||
                (it.inputType and InputType.TYPE_TEXT_FLAG_CAP_WORDS) != 0
        } ?: false
        session.onStartInput(caps)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        dynamicThemeContext = DynamicColors.wrapContextIfAvailable(
            ContextThemeWrapper(this, R.style.Theme_MyanglishKeyboard),
        )
        enterActionKind = resolveEnterActionKind(info)
        currentLayer = KeyboardLayer.ALPHA
        refreshKeyboardUi()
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
        session.onCursorMovedOutsideOurEdit()
    }

    private fun handleKey(spec: KeySpec, output: String) {
        when (spec.action) {
            KeyAction.CHAR -> session.handleCharacter(output, textTarget)
            KeyAction.SHIFT -> session.toggleShift()
            KeyAction.BACKSPACE -> session.handleBackspace(textTarget)
            KeyAction.ENTER -> session.handleEnter(textTarget)
            KeyAction.SPACE -> session.handleSpace(textTarget)
            KeyAction.MODE_SWITCH -> {
                val targetMode = when (session.mode) {
                    InputMode.MYANGLISH -> InputMode.MYANMAR_DIRECT
                    InputMode.MYANMAR_DIRECT -> InputMode.ENGLISH
                    InputMode.ENGLISH -> InputMode.MYANGLISH
                }
                currentLayer = KeyboardLayer.ALPHA
                session.setMode(targetMode, textTarget)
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
        }
    }

    private fun refreshKeyboardUi() {
        val ctx = dynamicThemeContext ?: this
        val palette = KeyboardPalette.resolve(ctx, prefs.themeId, prefs.showKeyBorders)
        rootContainer?.setBackgroundColor(palette.surface)
        candidateBar?.setPalette(palette)
        keyboardView?.setPalette(palette)
        emojiPicker?.setPalette(palette)

        val isEmoji = currentLayer == KeyboardLayer.EMOJI
        val isTheme = currentLayer == KeyboardLayer.THEME
        candidateBar?.setState(session.mode, isEmoji || isTheme, latestCandidates)

        when {
            isEmoji -> {
                keyboardView?.visibility = View.GONE
                themePicker?.visibility = View.GONE
                emojiPicker?.visibility = View.VISIBLE
            }
            isTheme -> {
                keyboardView?.visibility = View.GONE
                emojiPicker?.visibility = View.GONE
                themePicker?.visibility = View.VISIBLE
                themePicker?.bind(ctx, prefs.themeId, prefs.showKeyBorders, palette)
            }
            else -> {
                emojiPicker?.visibility = View.GONE
                themePicker?.visibility = View.GONE
                keyboardView?.visibility = View.VISIBLE
                val rows = KeyboardLayouts.buildRows(
                    mode = session.mode,
                    layer = currentLayer,
                    burmeseDigitsInSymbols = prefs.burmeseDigitsInSymbols,
                )
                keyboardView?.setKeyboardState(
                    mode = session.mode,
                    newRows = rows,
                    isShifted = session.shifted,
                    isCapsLock = session.capsLock,
                    enterAction = enterActionKind,
                )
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
