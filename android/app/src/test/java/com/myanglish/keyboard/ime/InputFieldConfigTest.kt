package com.myanglish.keyboard.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.myanglish.keyboard.prefs.InputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InputFieldConfigTest {

    private fun editorInfo(inputType: Int): EditorInfo = EditorInfo().apply {
        this.inputType = inputType
    }

    @Test
    fun nullAndPlainTextKeepDefaultTextBehavior() {
        val fromNull = InputFieldConfig.fromEditorInfo(null)
        assertEquals(InputFieldKind.TEXT, fromNull.kind)
        assertEquals(KeyboardLayer.ALPHA, fromNull.baseLayer)
        assertNull(fromNull.defaultMode)
        assertTrue(fromNull.persistModeChanges)
        assertTrue(fromNull.allowMyanglish)
        assertFalse(fromNull.hideKeyPreview)
        assertTrue(fromNull.showModeChips)
        assertFalse(fromNull.hideMyanglishChip)
        assertTrue(fromNull.showEmojiButton)

        val capText = InputFieldConfig.fromEditorInfo(
            editorInfo(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES),
        )
        assertTrue(capText.autoCapitalize)
    }

    @Test
    fun numberVariationsResolveFlagsAndPinPolicy() {
        val plain = InputFieldConfig.fromEditorInfo(editorInfo(InputType.TYPE_CLASS_NUMBER))
        assertEquals(InputFieldKind.NUMBER, plain.kind)
        assertEquals(KeyboardLayer.NUMPAD, plain.baseLayer)
        assertEquals(InputMode.ENGLISH, plain.defaultMode)
        assertFalse(plain.persistModeChanges)
        assertFalse(plain.allowDecimal)
        assertFalse(plain.allowSigned)
        assertFalse(plain.isPin)
        assertFalse(plain.hideKeyPreview)
        assertFalse(plain.showModeChips)
        assertFalse(plain.showEmojiButton)

        val signedDecimal = InputFieldConfig.fromEditorInfo(
            editorInfo(
                InputType.TYPE_CLASS_NUMBER or
                    InputType.TYPE_NUMBER_FLAG_DECIMAL or
                    InputType.TYPE_NUMBER_FLAG_SIGNED,
            ),
        )
        assertTrue(signedDecimal.allowDecimal)
        assertTrue(signedDecimal.allowSigned)
        assertFalse(signedDecimal.isPin)

        val pin = InputFieldConfig.fromEditorInfo(
            editorInfo(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD),
        )
        assertTrue(pin.isPin)
        assertTrue(pin.isPassword)
        assertTrue(pin.hideKeyPreview)
        assertFalse(pin.allowDecimal)
        assertFalse(pin.allowSigned)
    }

    @Test
    fun phoneAndDateTimeResolveNumpadConfigs() {
        val phone = InputFieldConfig.fromEditorInfo(editorInfo(InputType.TYPE_CLASS_PHONE))
        assertEquals(InputFieldKind.PHONE, phone.kind)
        assertEquals(KeyboardLayer.NUMPAD, phone.baseLayer)
        assertFalse(phone.showModeChips)
        assertFalse(phone.showEmojiButton)

        val date = InputFieldConfig.fromEditorInfo(
            editorInfo(InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_DATE),
        )
        assertEquals(InputFieldKind.DATETIME, date.kind)
        assertEquals(DateTimeVariation.DATE, date.dateTimeVariation)

        val time = InputFieldConfig.fromEditorInfo(
            editorInfo(InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME),
        )
        assertEquals(DateTimeVariation.TIME, time.dateTimeVariation)

        val dt = InputFieldConfig.fromEditorInfo(editorInfo(InputType.TYPE_CLASS_DATETIME))
        assertEquals(DateTimeVariation.NORMAL, dt.dateTimeVariation)
    }

    @Test
    fun emailUriPasswordAndNoSuggestionsApplyExpectedPolicies() {
        for (variation in listOf(
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
        )) {
            val email = InputFieldConfig.fromEditorInfo(editorInfo(InputType.TYPE_CLASS_TEXT or variation))
            assertEquals(InputFieldKind.EMAIL, email.kind)
            assertEquals(InputMode.ENGLISH, email.defaultMode)
            assertFalse(email.persistModeChanges)
            assertTrue(email.allowMyanglish)
            assertTrue(email.showModeChips)
            assertTrue(email.showEmojiButton)
        }

        val uri = InputFieldConfig.fromEditorInfo(
            editorInfo(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI),
        )
        assertEquals(InputFieldKind.URI, uri.kind)
        assertEquals(InputMode.ENGLISH, uri.defaultMode)
        assertFalse(uri.persistModeChanges)
        assertTrue(uri.allowMyanglish)

        for (variation in listOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        )) {
            val pw = InputFieldConfig.fromEditorInfo(editorInfo(InputType.TYPE_CLASS_TEXT or variation))
            assertEquals(InputFieldKind.PASSWORD, pw.kind)
            assertEquals(InputMode.ENGLISH, pw.defaultMode)
            assertFalse(pw.persistModeChanges)
            assertTrue(pw.isPassword)
            assertTrue(pw.hideKeyPreview)
            assertFalse(pw.allowMyanglish)
            assertTrue(pw.showModeChips)
            assertTrue(pw.hideMyanglishChip)
            assertFalse(pw.showEmojiButton)
        }

        val noSuggest = InputFieldConfig.fromEditorInfo(
            editorInfo(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS),
        )
        assertEquals(InputFieldKind.TEXT, noSuggest.kind)
        assertFalse(noSuggest.allowMyanglish)
        assertTrue(noSuggest.hideMyanglishChip)
        assertFalse(noSuggest.hideKeyPreview)
        assertTrue(noSuggest.showEmojiButton)
    }
}
