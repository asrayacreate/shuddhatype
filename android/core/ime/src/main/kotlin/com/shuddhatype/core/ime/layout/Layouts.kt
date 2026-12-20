package com.shuddhatype.core.ime.layout

import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.ime.privacy.EnterAction
import com.shuddhatype.core.ime.privacy.FieldKind
import com.shuddhatype.core.transliteration.Devanagari
import com.shuddhatype.core.transliteration.RomanToDevanagari

/**
 * Builds the key layouts. Pure data: no Android classes, so every layout is checked in unit
 * tests (all letters reachable, rows fit, one enter key, a way back from every layer).
 */
object Layouts {
    const val QWERTY_COLUMNS = 10f
    const val DEVANAGARI_COLUMNS = 11f
    const val PAD_COLUMNS = 4f

    /** Height of the number row and of the Devanagari vowel row, relative to a letter row. */
    const val SMALL_ROW = 0.8f

    const val DOTTED_CIRCLE = "\u25CC"

    private const val WIDE = 1.5f

    fun build(request: LayoutRequest): KeyboardLayout = when {
        request.fieldKind == FieldKind.NUMBER || request.fieldKind == FieldKind.NUMBER_PASSWORD ->
            pad("number", listOf("-", "+"), listOf(",", "."), request)
        request.fieldKind == FieldKind.DATETIME -> pad("datetime", listOf("/", ":"), listOf("-", "."), request)
        request.fieldKind == FieldKind.PHONE -> pad("phone", listOf("-", "+"), listOf("*", "#"), request)
        request.layer == Layer.SYMBOLS -> symbols(request)
        request.layer == Layer.SYMBOLS_MORE -> symbolsMore(request)
        request.language == InputLanguage.NEPALI_DEVANAGARI -> devanagari(request)
        else -> qwerty(request)
    }

    /** Name of the language on the space bar, written in its own script. */
    fun spaceLabel(language: InputLanguage): String = when (language) {
        InputLanguage.NEPALI_ROMAN -> "नेपाली · abc"
        InputLanguage.NEPALI_DEVANAGARI -> "नेपाली · कखग"
        InputLanguage.ENGLISH -> "English"
    }

    // ---- QWERTY: English and Roman Nepali ---------------------------------------------------

    private val QWERTY_ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

    /** The Devanagari letter each Roman key gives, taken from the converter so the two agree. */
    private val ROMAN_HINTS: Map<Char, String> by lazy {
        val converter = RomanToDevanagari()
        ('a'..'z').associateWith { letter ->
            val vowel = letter in "aeiou"
            converter.transliterate(if (vowel) letter.toString() else "${letter}a")
        }.filterValues { hint -> hint.isNotEmpty() && hint.all(Devanagari::isDevanagari) }
    }

    private fun qwerty(request: LayoutRequest): KeyboardLayout {
        val digits = digits(request)
        val rows = ArrayList<KeyRow>()
        if (request.numberRow) rows += KeyRow(digits.map { char(it) }, SMALL_ROW)

        rows += KeyRow(QWERTY_ROWS[0].mapIndexed { index, c -> letter(c, request, if (request.numberRow) null else digits[index]) })
        rows += KeyRow(QWERTY_ROWS[1].map { letter(it, request, null) })
        rows += KeyRow(listOf(shiftKey()) + QWERTY_ROWS[2].map { letter(it, request, null) } + backspaceKey())
        rows += bottomRow(request, lettersLabel = null)
        return KeyboardLayout("qwerty", QWERTY_COLUMNS, rows)
    }

    private fun letter(c: Char, request: LayoutRequest, digit: String?): Key {
        val text = if (request.shifted) c.uppercaseChar().toString() else c.toString()
        val devanagariHint = if (request.devanagariHints && request.language == InputLanguage.NEPALI_ROMAN) ROMAN_HINTS[c] else null
        return Key(KeyAction.Input(text), label = text, hint = devanagariHint ?: digit, longPress = digit)
    }

    // ---- Devanagari: letters in alphabet order ----------------------------------------------

    /** Independent vowel and its vowel sign. "अ" has no sign; its place holds the halant. */
    private val VOWELS = listOf(
        "अ" to "्", "आ" to "ा", "इ" to "ि", "ई" to "ी", "उ" to "ु",
        "ऊ" to "ू", "ए" to "े", "ऐ" to "ै", "ओ" to "ो", "औ" to "ौ",
    )
    private val CONSONANT_ROWS = listOf(
        listOf("क", "ख", "ग", "घ", "च", "छ", "ज", "झ", "ट", "ठ", "ड"),
        listOf("ढ", "ण", "त", "थ", "द", "ध", "न", "प", "फ", "ब", "भ"),
        listOf("म", "य", "र", "ल", "व", "श", "स", "ह"),
    )
    private val SHIFT_ROWS = listOf(
        listOf("ँ", "ः", "ृ", "ऋ", "ङ", "ञ", "ष", "क्ष", "त्र", "ज्ञ", "श्र"),
        listOf("१", "२", "३", "४", "५", "६", "७", "८", "९", "०", "ऽ"),
        listOf("ॐ", "्", "\u200D", "\u200C", "ड़", "ढ़", "फ़", "ज़", "?", "!", "॥"),
        listOf("\"", "'", "(", ")", "-", "/", ":", ";"),
    )

    private fun devanagari(request: LayoutRequest): KeyboardLayout {
        val rows = ArrayList<KeyRow>()
        if (request.shifted) {
            rows += KeyRow(SHIFT_ROWS[0].map(::devanagariKey), SMALL_ROW)
            rows += KeyRow(SHIFT_ROWS[1].map(::devanagariKey))
            rows += KeyRow(SHIFT_ROWS[2].map(::devanagariKey))
            rows += KeyRow(listOf(shiftKey()) + SHIFT_ROWS[3].map(::devanagariKey) + backspaceKey())
        } else {
            val vowelRow = VOWELS.map { (vowel, sign) -> devanagariKey(if (request.afterConsonant) sign else vowel) }
            rows += KeyRow(vowelRow + devanagariKey("ं"), SMALL_ROW)
            rows += KeyRow(CONSONANT_ROWS[0].map(::devanagariKey))
            rows += KeyRow(CONSONANT_ROWS[1].map(::devanagariKey))
            rows += KeyRow(listOf(shiftKey()) + CONSONANT_ROWS[2].map(::devanagariKey) + backspaceKey())
        }
        rows += bottomRow(request, lettersLabel = null)
        return KeyboardLayout("devanagari", DEVANAGARI_COLUMNS, rows)
    }

    private fun devanagariKey(text: String): Key = Key(KeyAction.Input(text), label = devanagariLabel(text))

    /** A sign that cannot stand alone is shown on a dotted circle; joiners get a name. */
    private fun devanagariLabel(text: String): String = when {
        text == "\u200D" -> "ZWJ"
        text == "\u200C" -> "ZWNJ"
        text.length == 1 && isCombining(text[0]) -> DOTTED_CIRCLE + text
        else -> text
    }

    private fun isCombining(c: Char): Boolean =
        Devanagari.isVowelSign(c) || Devanagari.isNasalOrVisarga(c) || c == Devanagari.VIRAMA || c == Devanagari.NUKTA

    // ---- Symbols ---------------------------------------------------------------------------

    private fun symbols(request: LayoutRequest): KeyboardLayout {
        val rows = listOf(
            KeyRow(digits(request).map { char(it) }),
            KeyRow(listOf("@", "#", "रु", "_", "&", "-", "+", "(", ")", "/").map { char(it) }),
            KeyRow(
                listOf(layerKey("=\\<", Layer.SYMBOLS_MORE)) +
                    listOf("*", "\"", "'", ":", ";", "!", "?").map { char(it) } +
                    backspaceKey(),
            ),
            bottomRow(request, lettersLabel = lettersLabel(request)),
        )
        return KeyboardLayout("symbols", QWERTY_COLUMNS, rows)
    }

    private fun symbolsMore(request: LayoutRequest): KeyboardLayout {
        val rows = listOf(
            KeyRow(listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "∆").map { char(it) }),
            KeyRow(listOf("£", "$", "€", "¥", "^", "°", "=", "{", "}", "\\").map { char(it) }),
            KeyRow(
                listOf(layerKey(symbolsLabel(request), Layer.SYMBOLS)) +
                    listOf("%", "©", "™", "[", "]", "<", ">").map { char(it) } +
                    backspaceKey(),
            ),
            bottomRow(request, lettersLabel = lettersLabel(request)),
        )
        return KeyboardLayout("symbols_more", QWERTY_COLUMNS, rows)
    }

    // ---- Number, phone and date pads --------------------------------------------------------

    /** Number fields always get plain 0-9: apps read these digits, whatever the language. */
    private fun pad(id: String, side: List<String>, bottom: List<String>, request: LayoutRequest): KeyboardLayout {
        fun digitsRow(a: String, b: String, c: String, last: Key) = KeyRow(listOf(char(a), char(b), char(c), last))
        val rows = listOf(
            digitsRow("1", "2", "3", function(side[0])),
            digitsRow("4", "5", "6", function(side[1])),
            digitsRow("7", "8", "9", backspaceKey(weight = 1f)),
            KeyRow(listOf(function(bottom[0]), char("0"), function(bottom[1]), enterKey(request.enter, weight = 1f))),
        )
        return KeyboardLayout(id, PAD_COLUMNS, rows)
    }

    // ---- Shared keys -----------------------------------------------------------------------

    private fun bottomRow(request: LayoutRequest, lettersLabel: String?): KeyRow {
        val nepali = request.language.isNepali
        val keys = ArrayList<Key>()
        keys += if (lettersLabel != null) layerKey(lettersLabel, Layer.LETTERS) else layerKey(symbolsLabel(request), Layer.SYMBOLS)
        if (request.languageKey) {
            keys += Key(KeyAction.NextLanguage, icon = KeyIcon.LANGUAGE, style = KeyStyle.FUNCTION)
        }
        keys += when (request.fieldKind) {
            FieldKind.EMAIL -> char("@", longPress = ",")
            FieldKind.URI -> char("/", longPress = ",")
            else -> char(",", longPress = "!")
        }
        keys += Key(KeyAction.Space, label = spaceLabel(request.language), style = KeyStyle.SPACE, stretch = true)
        keys += when {
            nepali && request.purnaBiram -> char("।", longPress = ".")
            nepali -> char(".", longPress = "।")
            else -> char(".", longPress = "?")
        }
        keys += enterKey(request.enter, weight = WIDE)
        return KeyRow(keys)
    }

    private fun digits(request: LayoutRequest): List<String> {
        val nepali = request.language.isNepali && request.nepaliDigits
        return "1234567890".map { if (nepali) Devanagari.toDevanagariDigit(it).toString() else it.toString() }
    }

    private fun symbolsLabel(request: LayoutRequest): String =
        if (request.language.isNepali && request.nepaliDigits) "?१२३" else "?123"

    private fun lettersLabel(request: LayoutRequest): String =
        if (request.language == InputLanguage.NEPALI_DEVANAGARI) "कखग" else "ABC"

    private fun char(text: String, longPress: String? = null) =
        Key(KeyAction.Input(text), label = text, hint = longPress, longPress = longPress)

    private fun function(text: String) = Key(KeyAction.Input(text), label = text, style = KeyStyle.FUNCTION)

    private fun shiftKey() = Key(KeyAction.Shift, icon = KeyIcon.SHIFT, style = KeyStyle.FUNCTION, weight = WIDE)

    private fun backspaceKey(weight: Float = WIDE) =
        Key(KeyAction.Backspace, icon = KeyIcon.BACKSPACE, style = KeyStyle.FUNCTION, weight = weight, repeatable = true)

    private fun layerKey(label: String, layer: Layer) =
        Key(KeyAction.ShowLayer(layer), label = label, style = KeyStyle.FUNCTION, weight = WIDE)

    private fun enterKey(action: EnterAction, weight: Float): Key {
        val icon = when (action) {
            EnterAction.NEWLINE -> KeyIcon.ENTER
            EnterAction.SEARCH -> KeyIcon.SEARCH
            EnterAction.DONE -> KeyIcon.DONE
            EnterAction.GO, EnterAction.SEND, EnterAction.NEXT, EnterAction.PREVIOUS -> KeyIcon.GO
        }
        return Key(KeyAction.Enter, icon = icon, style = KeyStyle.ACTION, weight = weight)
    }
}
