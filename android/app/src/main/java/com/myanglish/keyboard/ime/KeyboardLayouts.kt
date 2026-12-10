package com.myanglish.keyboard.ime

import com.myanglish.keyboard.prefs.InputMode

enum class KeyAction {
    CHAR,
    SHIFT,
    BACKSPACE,
    ENTER,
    SPACE,
    MODE_SWITCH,
    SYMBOLS,
    SYMBOLS_ALT,
    TOGGLE_DIGIT_SCRIPT,
    EMOJI,
    NONE,
}

data class KeySpec(
    val label: String,
    val output: String = label,
    val shiftLabel: String? = null,
    val shiftOutput: String? = null,
    val hint: String? = null,
    val longPressOptions: List<String> = emptyList(),
    val longPressOpensEmoji: Boolean = false,
    val action: KeyAction = KeyAction.CHAR,
    val weight: Float = 1.0f,
    val isAccent: Boolean = false,
    val isFunctional: Boolean = false,
    val isPill: Boolean = false,
)

enum class KeyboardLayer {
    ALPHA,
    NUMPAD,
    SYMBOLS_1,
    SYMBOLS_2,
    EMOJI,
    EMOJI_SEARCH,
    THEME,
}

enum class EnterActionKind {
    RETURN,
    SEARCH,
    GO,
    NEXT,
    DONE,
    SEND,
}

object KeyboardLayouts {
    private const val DOTTED_CIRCLE = "\u25CC"

    /**
     * Format Myanmar combining marks with a dotted circle (◌) for display on keycaps,
     * hints, and long-press popups—matching eimg/mboard's LetterKey.label(for:).
     */
    fun displayGlyph(value: String): String {
        if (value.isEmpty()) return value
        val first = value.codePointAt(0)
        return if (first in 0x102B..0x103E) "$DOTTED_CIRCLE$value" else value
    }

    fun isMyanmarText(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (cp in 0x1000..0x109F) return true
            i += Character.charCount(cp)
        }
        return false
    }

    fun isBurmeseDigitsOnly(text: String): Boolean {
        if (text.isEmpty()) return false
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (cp !in 0x1040..0x1049) return false
            i += Character.charCount(cp)
        }
        return true
    }

    private val arabicDigits = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    private val burmeseDigits = listOf("၁", "၂", "၃", "၄", "၅", "၆", "၇", "၈", "၉", "၀")
    private val asciiToBurmeseDigit = arabicDigits.zip(burmeseDigits).toMap()

    private fun numpadDigit(digit: String, includeBurmese: Boolean): KeySpec {
        val burmese = if (includeBurmese) asciiToBurmeseDigit[digit] else null
        return if (burmese != null) {
            KeySpec(
                label = digit,
                output = digit,
                hint = burmese,
                longPressOptions = listOf(burmese),
            )
        } else {
            KeySpec(label = digit, output = digit)
        }
    }

    private fun buildNumpadRows(fieldConfig: InputFieldConfig): List<List<KeySpec>> {
        val includeBurmese = when (fieldConfig.kind) {
            InputFieldKind.NUMBER -> !fieldConfig.isPin
            InputFieldKind.DATETIME -> true
            else -> false
        }
        val spacer = KeySpec("", output = "", action = KeyAction.NONE)
        val dashKey = when {
            fieldConfig.isPin -> spacer
            fieldConfig.kind == InputFieldKind.NUMBER && fieldConfig.allowSigned ->
                KeySpec("-", output = "-", hint = "+", longPressOptions = listOf("+"), isFunctional = true)
            fieldConfig.kind == InputFieldKind.NUMBER || fieldConfig.kind == InputFieldKind.PHONE ->
                KeySpec("-", output = "-", longPressOptions = listOf("+"), isFunctional = true)
            else ->
                KeySpec("-", output = "-", isFunctional = true)
        }
        val spaceKey = if (fieldConfig.isPin) {
            spacer
        } else {
            KeySpec("␣", output = " ", action = KeyAction.SPACE, isFunctional = true)
        }
        val backspaceKey = KeySpec("⌫", action = KeyAction.BACKSPACE, isFunctional = true)
        val enterKey = KeySpec("⏎", action = KeyAction.ENTER, isAccent = true, isPill = true)

        val row4 = when (fieldConfig.kind) {
            InputFieldKind.PHONE -> listOf(
                KeySpec("*", output = "*", hint = "(", longPressOptions = listOf("(", ")", "/")),
                KeySpec("0", output = "0", hint = "+", longPressOptions = listOf("+")),
                KeySpec("#", output = "#", hint = ",", longPressOptions = listOf(",", ";", ".")),
                enterKey,
            )
            InputFieldKind.DATETIME -> when (fieldConfig.dateTimeVariation) {
                DateTimeVariation.DATE -> listOf(
                    KeySpec("/", output = "/"),
                    numpadDigit("0", includeBurmese = true),
                    KeySpec(".", output = ".", longPressOptions = listOf(",")),
                    enterKey,
                )
                DateTimeVariation.TIME -> listOf(
                    KeySpec("AM", output = "AM", hint = "PM", longPressOptions = listOf("PM"), isFunctional = true),
                    numpadDigit("0", includeBurmese = true),
                    KeySpec(":", output = ":", longPressOptions = listOf(".")),
                    enterKey,
                )
                DateTimeVariation.NORMAL -> listOf(
                    KeySpec("/", output = "/"),
                    numpadDigit("0", includeBurmese = true),
                    KeySpec(":", output = ":", longPressOptions = listOf(".")),
                    enterKey,
                )
            }
            else -> if (fieldConfig.isPin) {
                listOf(
                    spacer,
                    numpadDigit("0", includeBurmese = false),
                    spacer,
                    enterKey,
                )
            } else {
                listOf(
                    KeySpec(",", output = ","),
                    numpadDigit("0", includeBurmese = true),
                    KeySpec(".", output = "."),
                    enterKey,
                )
            }
        }

        return listOf(
            listOf(
                numpadDigit("1", includeBurmese),
                numpadDigit("2", includeBurmese),
                numpadDigit("3", includeBurmese),
                dashKey,
            ),
            listOf(
                numpadDigit("4", includeBurmese),
                numpadDigit("5", includeBurmese),
                numpadDigit("6", includeBurmese),
                spaceKey,
            ),
            listOf(
                numpadDigit("7", includeBurmese),
                numpadDigit("8", includeBurmese),
                numpadDigit("9", includeBurmese),
                backspaceKey,
            ),
            row4,
        )
    }

    private fun numberRow(burmesePrimary: Boolean): List<KeySpec> {
        val primary = if (burmesePrimary) burmeseDigits else arabicDigits
        val secondary = if (burmesePrimary) arabicDigits else burmeseDigits
        return primary.indices.map { i ->
            KeySpec(
                label = primary[i],
                output = primary[i],
                hint = secondary[i],
                longPressOptions = listOf(secondary[i]),
            )
        }
    }

    private val qwertyRow1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p").map { KeySpec(it) }

    private val qwertyRow2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l").map { KeySpec(it) }

    private val qwertyRow3 = listOf(
        KeySpec("⇧", action = KeyAction.SHIFT, weight = 1.45f, isFunctional = true),
        KeySpec("z"), KeySpec("x"), KeySpec("c"), KeySpec("v"),
        KeySpec("b"), KeySpec("n"), KeySpec("m"),
        KeySpec("⌫", action = KeyAction.BACKSPACE, weight = 1.45f, isFunctional = true),
    )

    private fun latinBottomRow(mode: InputMode, fieldKind: InputFieldKind = InputFieldKind.TEXT): List<KeySpec> {
        val domainSuffixes = listOf(".com", ".net", ".org", ".edu", ".mm")
        val periodLongPress = when {
            fieldKind == InputFieldKind.EMAIL || fieldKind == InputFieldKind.URI -> {
                val base = domainSuffixes + listOf(",", "?", "!")
                if (mode == InputMode.MYANGLISH) listOf("။") + base else base
            }
            mode == InputMode.MYANGLISH -> listOf("။", "?", "!", ",", ";", ":")
            else -> listOf("?", "!", ",", ";", ":", "\"", "'")
        }
        val commaLongPress = if (mode == InputMode.MYANGLISH) {
            listOf("၊", "'", "\"")
        } else {
            listOf("'", "\"")
        }
        val modeBtnLabel = when (mode) {
            InputMode.MYANGLISH -> "MY"
            InputMode.MYANMAR_DIRECT -> "EN"
            InputMode.ENGLISH -> "မြန်"
        }
        val leftPunctKey = when (fieldKind) {
            InputFieldKind.EMAIL -> KeySpec(
                label = "@",
                longPressOptions = listOf("_", "-", ","),
                longPressOpensEmoji = true,
                weight = 0.95f,
            )
            InputFieldKind.URI -> KeySpec(
                label = "/",
                longPressOptions = listOf(":", "?", "&", "=", ","),
                longPressOpensEmoji = true,
                weight = 0.95f,
            )
            else -> KeySpec(
                label = ",",
                hint = if (mode == InputMode.MYANGLISH) "၊" else null,
                longPressOptions = commaLongPress,
                longPressOpensEmoji = true,
                weight = 0.95f,
            )
        }
        val spaceWeight = if (fieldKind == InputFieldKind.URI) 2.75f else 3.85f

        return buildList {
            add(KeySpec("?123", action = KeyAction.SYMBOLS, weight = 1.45f, isFunctional = true, isPill = true))
            add(leftPunctKey)
            add(KeySpec(modeBtnLabel, action = KeyAction.MODE_SWITCH, weight = 1.05f, isFunctional = true))
            add(KeySpec(mode.displayLabel, output = " ", action = KeyAction.SPACE, weight = spaceWeight))
            if (fieldKind == InputFieldKind.URI) {
                add(
                    KeySpec(
                        label = ".com",
                        output = ".com",
                        longPressOptions = listOf(".org", ".net", ".edu", ".mm", ".io"),
                        weight = 1.10f,
                    ),
                )
            }
            add(
                KeySpec(
                    label = ".",
                    hint = if (mode == InputMode.MYANGLISH) "။" else null,
                    longPressOptions = periodLongPress,
                    weight = 0.95f,
                ),
            )
            add(KeySpec("⏎", action = KeyAction.ENTER, weight = 1.55f, isAccent = true, isPill = true))
        }
    }

    // --- eimg/mboard Gboard/MyanSan 4-row Burmese Layout ---
    private val burmeseBaseRows = listOf(
        listOf("ဈ", "ဝ", "ဋ", "ုံ", "ော", "ဪ", "ရ", "ဂ", "ဟ", "၏"),
        listOf("ဆ", "တ", "န", "မ", "အ", "ပ", "က", "င", "သ", "စ"),
        listOf("ေ", "ျ", "ိ", "်", "ါ", "့", "ြ", "ု", "ူ", "း"),
        listOf("ဖ", "ထ", "ခ", "လ", "ဘ", "ည", "ာ", "ယ"),
    )

    private val burmeseShiftedRows = listOf(
        listOf("၁", "၂", "၃", "၄", "၅", "၆", "၇", "၈", "၉", "၀"),
        listOf("ဍ", "ဏ္ဍ", "ဣ", "၎င်း", "ဤ", "၌", "ဥ", "၍", "ဿ", "ဏ"),
        listOf("ဗ", "ှ", "ီ", "္", "ွ", "ံ", "ဲ", "ဒ", "ဓ", "ဏ္ဌ"),
        listOf("ဇ", "ဌ", "ဃ", "ဠ", "ဎ", "ဉ", "ဦ", "ဧ"),
    )

    private val burmeseTopHolds = listOf(
        listOf("ဍ္ဎ"),
        listOf("ကျပ်"),
        listOf("ဋ္ဌ"),
        listOf("င်္"),
        listOf("ေါ"),
        listOf("ဩ"),
        listOf("ၒ"),
        listOf("ၔ"),
        listOf("ၐ"),
        emptyList(),
    )

    private val additionalBurmeseHolds: Map<String, List<String>> = mapOf(
        "ဈ" to listOf("ဍ္ဍ"),
        "ဋ" to listOf("ဋ္ဋ"),
        "ဂ" to listOf("ဂ္ဂ", "ဂ္ဃ"),
        "ဆ" to listOf("ဍ္ဍ", "ဍ္ဎ"),
        "တ" to listOf("တ္တ", "တ္ထ"),
        "န" to listOf("န္တ", "န္ထ", "န္ဒ", "န္ဓ", "န္န"),
        "မ" to listOf("မ္ပ", "မ္ဗ", "မ္ဘ", "မ္မ"),
        "ပ" to listOf("ပ္ပ", "ပ္ဖ"),
        "က" to listOf("က္က", "က္ခ"),
        "င" to listOf("င်္"),
        "စ" to listOf("စ္စ", "စ္ဆ", "ဏ္ဋ", "ဏ္ဍ", "ဏ္ဌ", "ဏ္ဎ", "ဏ္ဏ"),
        "ေ" to listOf("ဗ္ဗ", "ဗ္ဘ"),
        "ု" to listOf("ဒ္ဒ", "ဒ္ဓ"),
        "ဖ" to listOf("ဇ္ဇ", "ဇ္ဈ"),
        "လ" to listOf("လ္လ"),
        "ည" to listOf("ဉ္စ", "ဉ္ဆ", "ဉ္ဇ", "ဉ္ဈ"),
    )

    // Gboard Android symbol hints shown in the top-right corner of the 4 Myanmar rows
    private val burmeseRowHints = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
        listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"),
        listOf("`", "*", "\"", "'", ":", ";", "!", "?", "\\", "%"),
        listOf("[", "]", "{", "}", "<", ">", "|", "^"),
    )

    /** Core Myanmar consonants used to compute a clean shared baseline without oversized stack distortion. */
    const val burmeseBaselineReference: String = "ကခဂဃငစဆဇဈညတထဒဓနပဖဗဘမယရလဝသဟဠအ"

    private fun buildBurmeseLetterRows(): List<List<KeySpec>> {
        val rows = mutableListOf<List<KeySpec>>()
        burmeseBaseRows.forEachIndexed { rowIdx, baseRow ->
            val specs = baseRow.mapIndexed { colIdx, glyph ->
                val shiftGlyph = burmeseShiftedRows[rowIdx][colIdx]
                val symbolHint = burmeseRowHints[rowIdx][colIdx]
                val primaryHolds = if (rowIdx == 0) burmeseTopHolds[colIdx] else emptyList()
                val additions = additionalBurmeseHolds[glyph].orEmpty()
                val holds = (listOf(symbolHint) + primaryHolds + additions).distinct()

                KeySpec(
                    label = displayGlyph(glyph),
                    output = glyph,
                    shiftLabel = displayGlyph(shiftGlyph),
                    shiftOutput = shiftGlyph,
                    hint = symbolHint,
                    longPressOptions = holds,
                )
            }
            if (rowIdx == 3) {
                rows.add(
                    listOf(KeySpec("⇧", action = KeyAction.SHIFT, weight = 1.0f, isFunctional = true)) +
                        specs +
                        listOf(KeySpec("⌫", action = KeyAction.BACKSPACE, weight = 1.0f, isFunctional = true)),
                )
            } else {
                rows.add(specs)
            }
        }
        rows.add(
            listOf(
                KeySpec("?၁၂၃", action = KeyAction.SYMBOLS, weight = 1.45f, isFunctional = true, isPill = true),
                KeySpec("၊", longPressOptions = listOf(",", "…"), longPressOpensEmoji = true, weight = 0.95f),
                KeySpec("EN", action = KeyAction.MODE_SWITCH, weight = 1.05f, isFunctional = true),
                KeySpec("မြန်မာ", output = " ", action = KeyAction.SPACE, weight = 3.85f),
                KeySpec("။", longPressOptions = listOf(".", ",", "?", "!", ":", ";"), weight = 0.95f),
                KeySpec("⏎", action = KeyAction.ENTER, weight = 1.55f, isAccent = true, isPill = true),
            ),
        )
        return rows
    }

    fun buildRows(
        mode: InputMode,
        layer: KeyboardLayer,
        burmeseDigitsInSymbols: Boolean,
        fieldConfig: InputFieldConfig = InputFieldConfig.TEXT,
    ): List<List<KeySpec>> {
        return when (layer) {
            KeyboardLayer.NUMPAD -> buildNumpadRows(fieldConfig)
            KeyboardLayer.ALPHA, KeyboardLayer.EMOJI_SEARCH -> {
                when (mode) {
                    InputMode.MYANGLISH, InputMode.ENGLISH -> listOf(
                        numberRow(burmesePrimary = false),
                        qwertyRow1,
                        qwertyRow2,
                        qwertyRow3,
                        latinBottomRow(mode, if (layer == KeyboardLayer.EMOJI_SEARCH) InputFieldKind.TEXT else fieldConfig.kind),
                    )
                    InputMode.MYANMAR_DIRECT -> buildBurmeseLetterRows()
                }
            }
            KeyboardLayer.SYMBOLS_1 -> {
                val digitLabel = if (burmeseDigitsInSymbols) "123" else "၁၂၃"
                listOf(
                    numberRow(burmesePrimary = burmeseDigitsInSymbols),
                    listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/").map { KeySpec(it) },
                    listOf("=", "%", "<", ">", "[", "]", "{", "}", "\\", "|").map { KeySpec(it) },
                    listOf(
                        KeySpec("=\\<", action = KeyAction.SYMBOLS_ALT, weight = 1.35f, isFunctional = true),
                        KeySpec("*"), KeySpec("\""), KeySpec("'"), KeySpec(":"),
                        KeySpec(";"), KeySpec("!"), KeySpec("?"),
                        KeySpec("⌫", action = KeyAction.BACKSPACE, weight = 1.35f, isFunctional = true),
                    ),
                    listOf(
                        KeySpec("ABC", action = KeyAction.SYMBOLS, weight = 1.45f, isFunctional = true, isPill = true),
                        KeySpec(",", longPressOptions = listOf("၊"), longPressOpensEmoji = true, weight = 0.95f),
                        KeySpec(digitLabel, action = KeyAction.TOGGLE_DIGIT_SCRIPT, weight = 1.05f, isFunctional = true),
                        KeySpec(mode.displayLabel, output = " ", action = KeyAction.SPACE, weight = 3.85f),
                        KeySpec(".", hint = "။", longPressOptions = listOf("။"), weight = 0.95f),
                        KeySpec("⏎", action = KeyAction.ENTER, weight = 1.55f, isAccent = true, isPill = true),
                    ),
                )
            }
            KeyboardLayer.SYMBOLS_2 -> {
                listOf(
                    numberRow(burmesePrimary = true),
                    listOf("~", "`", "±", "•", "√", "π", "÷", "×", "§", "∆").map { KeySpec(it) },
                    listOf("£", "¢", "€", "¥", "^", "°", "=", "≠", "…", "—").map { KeySpec(it) },
                    listOf(
                        KeySpec("?123", action = KeyAction.SYMBOLS, weight = 1.35f, isFunctional = true),
                        KeySpec("%"), KeySpec("©"), KeySpec("®"), KeySpec("™"),
                        KeySpec("✓"), KeySpec("["), KeySpec("]"),
                        KeySpec("⌫", action = KeyAction.BACKSPACE, weight = 1.35f, isFunctional = true),
                    ),
                    listOf(
                        KeySpec("ABC", action = KeyAction.SYMBOLS, weight = 1.45f, isFunctional = true, isPill = true),
                        KeySpec("«", weight = 0.95f),
                        KeySpec("123", action = KeyAction.TOGGLE_DIGIT_SCRIPT, weight = 1.05f, isFunctional = true),
                        KeySpec(mode.displayLabel, output = " ", action = KeyAction.SPACE, weight = 3.85f),
                        KeySpec("။", longPressOptions = listOf("»", ".", "၊"), weight = 0.95f),
                        KeySpec("⏎", action = KeyAction.ENTER, weight = 1.55f, isAccent = true, isPill = true),
                    ),
                )
            }
            KeyboardLayer.EMOJI, KeyboardLayer.THEME -> emptyList()
        }
    }
}
