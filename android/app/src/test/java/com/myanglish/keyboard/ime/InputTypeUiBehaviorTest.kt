package com.myanglish.keyboard.ime

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.myanglish.keyboard.prefs.InputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InputTypeUiBehaviorTest {

    private fun collectPillTexts(bar: CandidateBarView): List<String> {
        val scroll = (0 until bar.childCount)
            .map { bar.getChildAt(it) }
            .filterIsInstance<HorizontalScrollView>()
            .first()
        val strip = scroll.getChildAt(0) as LinearLayout
        return (0 until strip.childCount)
            .mapNotNull { (strip.getChildAt(it) as? TextView)?.text?.toString() }
    }

    private fun findByContentDesc(root: View, desc: String): View? {
        if (root.contentDescription == desc) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findByContentDesc(root.getChildAt(i), desc)?.let { return it }
            }
        }
        return null
    }

    @Test
    fun candidateBarAdaptsChipsAndEmojiButtonPerFieldPolicy() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bar = CandidateBarView(context)
        val emojiBtn = findByContentDesc(bar, "Emoji")!!
        val themeBtn = findByContentDesc(bar, "Themes")!!
        val settingsBtn = findByContentDesc(bar, "Settings")!!

        // Regular text: all 3 mode chips + emoji button visible
        bar.setState(
            mode = InputMode.MYANGLISH,
            isPanelOpen = false,
            candidates = emptyList(),
            showModeChips = true,
            hideMyanglishChip = false,
            showEmojiButton = true,
        )
        assertEquals(listOf("Myanglish", "မြန်မာ", "English"), collectPillTexts(bar))
        assertEquals(View.VISIBLE, emojiBtn.visibility)
        assertEquals(View.VISIBLE, themeBtn.visibility)
        assertEquals(View.VISIBLE, settingsBtn.visibility)

        // Password: hides Myanglish chip and emoji button; keeps မြန်မာ/English + theme/settings
        bar.setState(
            mode = InputMode.ENGLISH,
            isPanelOpen = false,
            candidates = emptyList(),
            showModeChips = true,
            hideMyanglishChip = true,
            showEmojiButton = false,
        )
        assertEquals(listOf("မြန်မာ", "English"), collectPillTexts(bar))
        assertEquals(View.GONE, emojiBtn.visibility)
        assertEquals(View.VISIBLE, themeBtn.visibility)
        assertEquals(View.VISIBLE, settingsBtn.visibility)

        // Numpad: hides all mode chips and emoji button; keeps theme/settings
        bar.setState(
            mode = InputMode.ENGLISH,
            isPanelOpen = false,
            candidates = emptyList(),
            showModeChips = false,
            hideMyanglishChip = true,
            showEmojiButton = false,
        )
        assertTrue(collectPillTexts(bar).isEmpty())
        assertEquals(View.GONE, emojiBtn.visibility)
        assertEquals(View.VISIBLE, themeBtn.visibility)
        assertEquals(View.VISIBLE, settingsBtn.visibility)
    }

    @Test
    fun pinNumpadSpacerSlotsDoNotTriggerKeyPress() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val kv = KeyboardView(context)
        val pressedOutputs = mutableListOf<String>()
        kv.onKeyPress = { spec, output -> pressedOutputs.add("${spec.action}:$output") }

        val pinRows = KeyboardLayouts.buildRows(
            mode = InputMode.ENGLISH,
            layer = KeyboardLayer.NUMPAD,
            burmeseDigitsInSymbols = false,
            fieldConfig = InputFieldConfig(kind = InputFieldKind.NUMBER, isPin = true, isPassword = true),
        )
        kv.setKeyboardState(
            mode = InputMode.ENGLISH,
            newRows = pinRows,
            isShifted = false,
            isCapsLock = false,
            hidePreviewPopup = true,
        )
        kv.measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY),
        )
        kv.layout(0, 0, 400, 240)

        // Tap bottom-left spacer (row 4, col 1: around x=50, y=210) -> ignored
        val downSpacer = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 50f, 210f, 0)
        assertFalse(kv.onTouchEvent(downSpacer))
        downSpacer.recycle()
        assertTrue(pressedOutputs.isEmpty())

        // Tap bottom-center '0' (row 4, col 2: around x=150, y=210) -> emits CHAR:0
        val downZero = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 150f, 210f, 0)
        val upZero = MotionEvent.obtain(0L, 10L, MotionEvent.ACTION_UP, 150f, 210f, 0)
        assertTrue(kv.onTouchEvent(downZero))
        assertTrue(kv.onTouchEvent(upZero))
        downZero.recycle()
        upZero.recycle()
        assertEquals(listOf("CHAR:0"), pressedOutputs)
    }
}
