package com.shuddhatype.core.ime.layout

import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.ime.privacy.EnterAction
import com.shuddhatype.core.ime.privacy.FieldKind
import com.shuddhatype.core.transliteration.Devanagari

/**
 * Builds the key layouts. Pure data: no Android classes, so every layout is checked in unit
 * tests (all letters reachable, rows fit, one enter key, a way back from every layer).
 */
object Layouts {
    const val QWERTY_COLUMNS = 10f
    const val DEVANAGARI_COLUMNS = 10f
    const val PAD_COLUMNS = 4f

    /** Height of the number row, relative to a letter row. */
    const val SMALL_ROW = 0.8f

    const val DOTTED_CIRCLE = "\u25CC"

    private const val WIDE = 1.5f

    // Bottom row widths, in key units. The space bar takes what is left: about six keys on a
    // ten-key row, the widest it goes before the mode and 123 keys become hard to hit.
    private const val MODE_KEY = 1.05f
    private const val LAYER_KEY = 1.05f
    private const val LETTERS_KEY = 1.15f
    private const val MARK_KEY = 0.85f
    private const val ENTER_KEY = 1.1f
    private const val DATE_KEY = 1.3f
    private const val TEMPLATES_KEY = 1.5f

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

    /**
     * What each letter key types when it is held, position by position. The same symbols in the
     * same places as the classic ShuddhaType keyboard, so a thumb that knows them keeps them.
     */
    private val QWERTY_HOLD = listOf("@#\$_&-+()/", "*\"':;!?~=", "%\\|<>[]")

    private fun qwerty(request: LayoutRequest): KeyboardLayout {
        val rows = ArrayList<KeyRow>()
        if (request.numberRow) rows += KeyRow(digitKeys(request), SMALL_ROW)
        rows += KeyRow(letterKeys(0, request))
        rows += KeyRow(letterKeys(1, request))
        rows += KeyRow(listOf(shiftKey()) + letterKeys(2, request) + backspaceKey())
        rows += lettersBottomRow(request)
        return KeyboardLayout("qwerty", QWERTY_COLUMNS, rows)
    }

    private fun letterKeys(row: Int, request: LayoutRequest): List<Key> = QWERTY_ROWS[row].mapIndexed { index, c ->
        val text = if (request.shifted) c.uppercaseChar().toString() else c.toString()
        char(text, hold = QWERTY_HOLD[row][index].toString())
    }

    // ---- Devanagari: the classic ShuddhaType direct page -----------------------------------

    /*
     * Two pages with every key where the classic keyboard had it: on a direct page muscle
     * memory is the whole value, so nothing moves. The first page is the vowel signs and the
     * most used consonants; ⇧ turns over all three rows to the vowels, the remaining consonants
     * and the conjuncts the alphabet counts as letters. Five rare marks hang on a hold of a key
     * of their own kind, written "key|hold": ञ under ज, ॐ under ँ, ः under ं, ऽ under ् and
     * ऋ under ृ. That makes 63 characters, the whole alphabet.
     */
    private val DEVANAGARI_PAGE = listOf(
        listOf("ा", "ि", "ी", "ु", "ू", "े", "ै", "ो", "ौ"),
        listOf("क", "ख", "ग", "घ", "च", "छ", "ज|ञ", "झ", "ट", "ठ"),
        listOf("य", "र", "ल", "व", "स", "श", "ह", "ँ|ॐ", "ं|ः", "्|ऽ"),
    )
    private val DEVANAGARI_SHIFT_PAGE = listOf(
        listOf("अ", "आ", "इ", "ई", "उ", "ऊ", "ए", "ऐ", "ओ"),
        listOf("ड", "त", "थ", "द", "ध", "न", "प", "ब", "भ", "म"),
        listOf("औ", "ृ|ऋ", "ङ", "ढ", "ण", "फ", "ष", "क्ष", "त्र", "ज्ञ"),
    )

    private fun devanagari(request: LayoutRequest): KeyboardLayout {
        val page = if (request.shifted) DEVANAGARI_SHIFT_PAGE else DEVANAGARI_PAGE
        val rows = ArrayList<KeyRow>()
        if (request.numberRow) rows += KeyRow(digitKeys(request), SMALL_ROW)
        // Nine keys share the width of ten: the vowel signs are the most used keys on the page.
        rows += KeyRow(page[0].map { glyph(it, DEVANAGARI_COLUMNS / page[0].size) })
        rows += KeyRow(page[1].map { glyph(it, DEVANAGARI_COLUMNS / page[1].size) })
        // Ten letters between ⇧ and ⌫, each a little narrower so that all of them fit.
        val unit = DEVANAGARI_COLUMNS / (page[2].size + 2 * WIDE)
        rows += KeyRow(listOf(shiftKey(WIDE * unit)) + page[2].map { glyph(it, unit) } + backspaceKey(WIDE * unit))
        rows += lettersBottomRow(request)
        return KeyboardLayout("devanagari", DEVANAGARI_COLUMNS, rows)
    }

    /** A Devanagari key from its "key|hold" entry. */
    private fun glyph(spec: String, weight: Float): Key {
        val text = spec.substringBefore('|')
        val hold = spec.substringAfter('|', "").ifEmpty { null }
        return Key(
            action = KeyAction.Input(text),
            label = devanagariLabel(text),
            weight = weight,
            hint = hold?.let(::devanagariLabel),
            longPress = hold?.let { KeyAction.Input(it) },
        )
    }

    /** A sign that cannot stand alone is shown on a dotted circle. */
    private fun devanagariLabel(text: String): String =
        if (text.length == 1 && isCombining(text[0])) DOTTED_CIRCLE + text else text

    private fun isCombining(c: Char): Boolean =
        Devanagari.isVowelSign(c) || Devanagari.isNasalOrVisarga(c) || c == Devanagari.VIRAMA || c == Devanagari.NUKTA

    // ---- Symbols ---------------------------------------------------------------------------

    private fun symbols(request: LayoutRequest): KeyboardLayout {
        val rows = listOf(
            KeyRow(digitKeys(request)),
            // The rupee sign hangs on the dollar key: it is the one a Nepali price needs.
            KeyRow("@#\$_&-+()/".map { if (it == '$') char("$", hold = "रु") else char(it.toString()) }),
            KeyRow(
                listOf(layerKey("=\\<", Layer.SYMBOLS_MORE)) +
                    "*\"':;!?".map { char(it.toString()) } +
                    backspaceKey(),
            ),
            symbolsBottomRow(request),
        )
        return KeyboardLayout("symbols", QWERTY_COLUMNS, rows)
    }

    private fun symbolsMore(request: LayoutRequest): KeyboardLayout {
        val rows = listOf(
            KeyRow(listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "∆").map { char(it) }),
            KeyRow(listOf("£", "रु", "€", "¥", "^", "°", "=", "{", "}", "\\").map { char(it) }),
            KeyRow(
                listOf(layerKey(symbolsLabel(request), Layer.SYMBOLS)) +
                    listOf("%", "©", "™", "[", "]", "<", ">").map { char(it) } +
                    backspaceKey(),
            ),
            symbolsBottomRow(request),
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

    /**
     * Five keys: mode, 123, space, sentence mark, enter. The comma sits on a hold of the
     * sentence mark; a key that is not there leaves its room to the space bar.
     */
    private fun lettersBottomRow(request: LayoutRequest): KeyRow {
        val keys = ArrayList<Key>()
        if (request.languageKey) {
            // Shows the mode in use; a tap moves to the next one.
            keys += Key(KeyAction.NextLanguage, label = request.language.shortLabel, style = KeyStyle.FUNCTION, weight = MODE_KEY)
        }
        keys += layerKey(symbolsLabel(request), Layer.SYMBOLS, LAYER_KEY, emoji = request.emojiKey)
        // Address fields get the one character every address needs.
        when (request.fieldKind) {
            FieldKind.EMAIL -> keys += char("@", weight = MARK_KEY)
            FieldKind.URI -> keys += char("/", weight = MARK_KEY)
            else -> Unit
        }
        keys += spaceKey(request)
        keys += sentenceKey(request, symbolsLayer = false)
        keys += enterKey(request.enter, ENTER_KEY)
        return KeyRow(keys)
    }

    /**
     * Back to the letters, the keys for writing papers, space, sentence mark, enter. The paper
     * keys are left out where a password, a number or an address is typed.
     */
    private fun symbolsBottomRow(request: LayoutRequest): KeyRow {
        val keys = ArrayList<Key>()
        keys += layerKey(lettersLabel(request.language), Layer.LETTERS, LETTERS_KEY, emoji = request.emojiKey)
        if (request.documentKeys) {
            keys += Key(KeyAction.Date, label = DATE_LABEL, style = KeyStyle.FUNCTION, weight = DATE_KEY)
            keys += Key(KeyAction.Templates, label = TEMPLATES_LABEL, style = KeyStyle.FUNCTION, weight = TEMPLATES_KEY)
        }
        keys += spaceKey(request)
        keys += sentenceKey(request, symbolsLayer = true)
        keys += enterKey(request.enter, ENTER_KEY)
        return KeyRow(keys)
    }

    /** The word is the same in every mode: the date it gives is a Nepali one. */
    const val DATE_LABEL = "मिति"
    const val TEMPLATES_LABEL = "ढाँचा"

    private fun spaceKey(request: LayoutRequest) =
        Key(KeyAction.Space, label = spaceLabel(request.language), style = KeyStyle.SPACE, stretch = true)

    /**
     * The key that ends a sentence, with the comma on a hold. Nepali modes give the purna biram
     * on the letters and the full stop on the symbols page, so both are one key away; with the
     * purna biram switched off it is the other way round.
     */
    private fun sentenceKey(request: LayoutRequest, symbolsLayer: Boolean): Key {
        val purnaBiram = request.language.isNepali && request.purnaBiram != symbolsLayer
        return char(if (purnaBiram) "।" else ".", hold = ",", weight = MARK_KEY)
    }

    /** Fields whose text must stay Latin: holding a digit gives nothing else there. */
    private val LATIN_FIELDS = setOf(FieldKind.PASSWORD, FieldKind.EMAIL, FieldKind.URI)

    /** The digit keys: the digit in one script, and the same digit in the other on a hold. */
    private fun digitKeys(request: LayoutRequest): List<Key> {
        val nepaliFirst = nepaliDigits(request)
        val bothScripts = request.fieldKind !in LATIN_FIELDS
        return "1234567890".map { latin ->
            val nepali = Devanagari.toDevanagariDigit(latin).toString()
            when {
                !bothScripts -> char(latin.toString())
                nepaliFirst -> char(nepali, hold = latin.toString())
                else -> char(latin.toString(), hold = nepali)
            }
        }
    }

    private fun nepaliDigits(request: LayoutRequest): Boolean = request.language.isNepali && request.nepaliDigits

    private fun symbolsLabel(request: LayoutRequest): String = if (nepaliDigits(request)) "१२३" else "123"

    /** What the key that leads back to the letters says. */
    fun lettersLabel(language: InputLanguage): String =
        if (language == InputLanguage.NEPALI_DEVANAGARI) "कखग" else "ABC"

    /** The corner mark of a key that opens the emoji pad when held. A plain sign, drawn by every font. */
    const val EMOJI_HINT = "☺"

    /** A key that types [text]; [hold] is typed instead when the key is held. */
    private fun char(text: String, hold: String? = null, weight: Float = 1f) =
        Key(KeyAction.Input(text), label = text, weight = weight, hint = hold, longPress = hold?.let { KeyAction.Input(it) })

    private fun function(text: String) = Key(KeyAction.Input(text), label = text, style = KeyStyle.FUNCTION)

    private fun shiftKey(weight: Float = WIDE) = Key(KeyAction.Shift, icon = KeyIcon.SHIFT, style = KeyStyle.FUNCTION, weight = weight)

    private fun backspaceKey(weight: Float = WIDE) =
        Key(KeyAction.Backspace, icon = KeyIcon.BACKSPACE, style = KeyStyle.FUNCTION, weight = weight, repeatable = true)

    private fun layerKey(label: String, layer: Layer, weight: Float = WIDE, emoji: Boolean = false) = Key(
        action = KeyAction.ShowLayer(layer),
        label = label,
        style = KeyStyle.FUNCTION,
        weight = weight,
        hint = if (emoji) EMOJI_HINT else null,
        longPress = if (emoji) KeyAction.Emoji else null,
    )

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
