package com.shuddhatype.core.nepali

/**
 * Preeti, both ways.
 *
 * Preeti is a font, not an encoding. A Preeti document is plain Latin text whose glyphs happen to
 * be drawn as Nepali, so काठमाण्डू is stored as `sf7df08"` and reads as Nepali only while the font
 * is installed. Offices, schools and presses have decades of paperwork in it that cannot be
 * searched or pasted into anything modern until it is converted, and many presses and design
 * tools still ask for text the other way round.
 *
 * [toUnicode] maps each key to the Devanagari its glyph draws and then repairs the order: Preeti
 * stores text as it is drawn (ि before its consonant, the reph after its syllable) and Unicode as
 * it is spoken. [fromUnicode] does the reverse, one syllable at a time.
 *
 * The key table and most of the repairs come from the MIT-licensed `preeti2unicode` package by
 * Roj Tamang and Navraj Bhattarai (see THIRD_PARTY_NOTICES.md). Three keys are corrected here to
 * what the font draws: `-` and `_` are the brackets ( and ), and `°` is ड्ढ.
 */
object Preeti {

    /**
     * Preeti text as Unicode.
     *
     * Devanagari already in [text] is left exactly as it is, so a document that was converted in
     * part is not damaged by a second pass. Anything Preeti has no glyph for passes through.
     * English cannot be told apart from Preeti (both are Latin letters), so it is converted too.
     */
    fun toUnicode(text: String): String {
        if (text.isEmpty()) return text
        val out = StringBuilder(text.length * 2)
        var start = 0
        while (start < text.length) {
            val unicode = isUnicodeNepali(text[start])
            var end = start + 1
            while (end < text.length && isUnicodeNepali(text[end]) == unicode) end++
            if (unicode) out.append(text, start, end) else out.append(convertRun(text, start, end))
            start = end
        }
        return out.toString()
    }

    /**
     * Unicode text as it is typed in Preeti.
     *
     * Latin digits come out as the keys for Devanagari digits, because the font draws no others.
     * English words, e-mail addresses and links are left as they are: Preeti cannot draw them, so
     * they need another font whatever is done here.
     */
    fun fromUnicode(text: String): String = write(text, lacking = null)

    /**
     * The signs in [text] that Preeti cannot draw and [fromUnicode] therefore leaves as they are,
     * each once, in the order they appear: `#`, `*`, `&`, a bullet. Their keys draw something
     * else in the font, so the reader of the result has to be told. English words do not count.
     */
    fun signsPreetiLacks(text: String): String {
        val lacking = LinkedHashSet<Char>()
        write(text, lacking)
        return lacking.joinToString("")
    }

    private fun write(text: String, lacking: MutableSet<Char>?): String {
        if (text.isEmpty()) return text
        val out = StringBuilder(text.length * 2)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            i = when {
                isConsonant(c) -> syllable(text, i, out)
                isLatinStart(c) -> latin(text, i, out, lacking)
                else -> other(text, i, out, lacking)
            }
        }
        return out.toString()
    }

    /**
     * True when [text] can be read as Preeti: it holds Preeti keys, and it is not text that is in
     * Unicode already (Devanagari with nothing but digits and punctuation around it).
     */
    fun looksLikePreeti(text: String): Boolean {
        var keys = false
        var latinLetters = false
        var devanagari = false
        for (c in text) {
            if (isPreetiKey(c)) keys = true
            if (isLatinLetter(c)) latinLetters = true
            if (isDevanagari(c)) devanagari = true
        }
        return keys && (latinLetters || !devanagari)
    }

    /** True when [text] holds any Devanagari, the only thing [fromUnicode] has work to do on. */
    fun looksLikeUnicode(text: String): Boolean = text.any(::isDevanagari)

    // ---------------------------------------------------------------- Preeti to Unicode

    private fun convertRun(text: String, start: Int, end: Int): String {
        val mapped = StringBuilder((end - start) * 2)
        var keys = false
        for (i in start until end) {
            val c = text[i]
            val drawn = TO_UNICODE[c]
            if (drawn != null) mapped.append(drawn) else mapped.append(c)
            if (drawn != null || c == RIGHT_HALF || c == REPH) keys = true
        }
        // The spaces between Unicode words: nothing was typed in Preeti, nothing to repair.
        if (!keys) return mapped.toString()
        var out = mapped.toString()
        for ((pattern, replacement) in REPAIRS) out = pattern.replace(out, replacement)
        return out
    }

    /** The key that turns प into फ, भ into झ, उ into ऊ, त्र into क्र and त्त into क्त. */
    private const val RIGHT_HALF = 'm'

    /** The key for the reph, typed after the syllable it is drawn over. */
    private const val REPH = '{'

    /** One Preeti key to the Devanagari its glyph draws. */
    private val TO_UNICODE: Map<Char, String> = buildMap {
        val keys = mapOf(
            '!' to "१", '"' to "ू", '#' to "३", '$' to "४",
            '%' to "५", '&' to "७", '\'' to "ु", '(' to "९",
            ')' to "०", '*' to "८", '+' to "ं", ',' to ",",
            '-' to "(", '.' to "।", '/' to "र", '0' to "ण्",
            '1' to "ज्ञ", '2' to "द्द", '3' to "घ", '4' to "द्ध",
            '5' to "छ", '6' to "ट", '7' to "ठ", '8' to "ड",
            '9' to "ढ", ':' to "स्", ';' to "स", '<' to "?",
            '=' to ".", '>' to "श्र", '?' to "रु", '@' to "२",
            'A' to "ब्", 'B' to "द्य", 'C' to "ऋ", 'D' to "म्",
            'E' to "भ्", 'F' to "ँ", 'G' to "न्", 'H' to "ज्",
            'I' to "क्ष्", 'J' to "व्", 'K' to "प्", 'L' to "ी",
            'M' to "ः", 'N' to "ल्", 'O' to "इ", 'P' to "ए",
            'Q' to "त्त", 'R' to "च्", 'S' to "क्", 'T' to "त्",
            'U' to "ग्", 'V' to "ख्", 'W' to "ध्", 'X' to "ह्",
            'Y' to "थ्", 'Z' to "श्", '[' to "ृ", '\\' to "्",
            ']' to "े", '^' to "६", '_' to ")", '`' to "ञ",
            'a' to "ब", 'b' to "द", 'c' to "अ", 'd' to "म",
            'e' to "भ", 'f' to "ा", 'g' to "न", 'h' to "ज",
            'i' to "ष्", 'j' to "व", 'k' to "प", 'l' to "ि",
            'n' to "ल", 'o' to "य", 'p' to "उ", 'q' to "त्र",
            'r' to "च", 's' to "क", 't' to "त", 'u' to "ग",
            'v' to "ख", 'w' to "ध", 'x' to "ह", 'y' to "थ",
            'z' to "श", '|' to "्र", '}' to "ै", '~' to "ञ्",
            '¡' to "ज्ञ्", '¢' to "द्घ", '£' to "घ्", '¤' to "झ्",
            '¥' to "र्\u200D", '§' to "ट्ट", '©' to "र", 'ª' to "ङ",
            '«' to "्र", '°' to "ड्ढ", '±' to "+", '´' to "झ",
            '¶' to "ठ्ठ", '¿' to "रू", 'Å' to "हृ", 'Æ' to "”",
            'Ë' to "ङ्ग", 'Ì' to "न्न", 'Í' to "ङ्क", 'Î' to "ङ्ख",
            'Ò' to "¨", 'Ö' to "=", '×' to "×", 'Ø' to "्य",
            'Ù' to ";", 'Ú' to "’", 'Û' to "!", 'Ü' to "%",
            'Ý' to "ट्ठ", 'ß' to "द्म", 'å' to "द्व", 'æ' to "“",
            'ç' to "ॐ", '÷' to "/", 'ˆ' to "फ्", '˜' to "ऽ",
            '‘' to "ॅ", '„' to "ध्र", '•' to "ड्ड", '…' to "‘",
            '‰' to "झ्", '‹' to "ङ्घ", '›' to "द्र",
        )
        putAll(keys)
        // The same nine keys as they arrive when old text was read as Latin-1 instead of Windows-1252.
        for ((latin1, windows) in LATIN1_TWINS) put(latin1, keys.getValue(windows))
    }

    /** Signs that follow a consonant: vowel signs, then the nasal signs and the visarga. */
    private const val SIGNS = "ािीुूृेैोौंःँ"

    /** [SIGNS] without ि, which Preeti types before the consonant and is moved by its own rule. */
    private const val SIGNS_AFTER = "ाीुूृेैोौंःँ"

    /**
     * The half letters in front of the last letter of a conjunct, the र that keeps its shape with
     * its joiner included. No conjunct has more than a few.
     */
    private const val HALVES = "(?:.्\u200D?){0,8}"

    /**
     * Drawing order to spoken order. The rules run in sequence and several exist only to tidy up
     * after an earlier one, so their order matters.
     *
     * Every repetition is bounded: a syllable has a handful of half letters and signs at most,
     * and an open-ended one would make a page of colons or of one key cost its length squared.
     */
    private val REPAIRS: List<Pair<Regex, String>> = listOf(
        // ण, ष and क्ष are typed as their half form and the stem ा: 0f, if, If.
        "्ा" to "",
        // The right half m belongs straight after its letter; careful typists put the signs that
        // sit on the stem first (k]m for फे, k|m for फ्र).
        "(त्र|त्त|[उभप])((?:्र)?[$SIGNS_AFTER]{0,6})m" to "$1m$2",
        "त्रm" to "क्र",
        "त्तm" to "क्त",
        "उm" to "ऊ",
        "भm" to "झ",
        "पm" to "फ",
        "इ\\{" to "ई",
        // ि is typed before the whole conjunct it is drawn in front of. This runs after the m
        // rules, so that lkm reads फि.
        "ि($HALVES[^्])" to "$1ि",
        // The reph is typed after its syllable: move it in front of the syllable's signs, then
        // in front of the half letters of the conjunct.
        "(.[$SIGNS]{0,6}?)\\{" to "{$1",
        "($HALVES)\\{" to "{$1",
        "\\{" to "र्",
        "([$SIGNS_AFTER]{1,6}?)(्$HALVES[^्])" to "$2$1",
        "्([$SIGNS_AFTER]{1,6}?)($HALVES[^्])" to "्$2$1",
        // A nasal sign typed before the vowel sign belongs after it. Not after the visarga.
        "([ंँ])([ािीुूृेैोौ]{0,6})" to "$2$1",
        "ँँ" to "ँ",
        "ंं" to "ं",
        "ेे" to "े",
        "ैै" to "ै",
        "ुु" to "ु",
        "ूू" to "ू",
        // The visarga key doubles as the colon: after a figure, a space or nothing it is a colon.
        "(?m)(^|[\\s०-९])ः" to "$1:",
        "टृ" to "ट्ट",
        "ेा" to "ाे",
        "ैा" to "ाै",
        "अाे" to "ओ",
        "अाै" to "औ",
        "अा" to "आ",
        "एे" to "ऐ",
        "ाे" to "ो",
        "ाै" to "ौ",
        "आॅ" to "ऑ",
        "ाॅ" to "ॉ",
        "एॅ" to "ऍ",
    ).map { Regex(it.first) to it.second }

    // ---------------------------------------------------------------- Unicode to Preeti

    private const val HALANT = '्'
    private const val ZWNJ = '\u200C'
    private const val ZWJ = '\u200D'
    private const val RA = 'र'
    private const val YA = 'य'

    /** A consonant as a whole letter. ण and ष have no glyph of their own: half form and stem. */
    private val FULL: Map<Char, String> = mapOf(
        'क' to "s", 'ख' to "v", 'ग' to "u", 'घ' to "3", 'ङ' to "ª",
        'च' to "r", 'छ' to "5", 'ज' to "h", 'झ' to "em", 'ञ' to "`",
        'ट' to "6", 'ठ' to "7", 'ड' to "8", 'ढ' to "9", 'ण' to "0f",
        'त' to "t", 'थ' to "y", 'द' to "b", 'ध' to "w", 'न' to "g",
        'प' to "k", 'फ' to "km", 'ब' to "a", 'भ' to "e", 'म' to "d",
        'य' to "o", 'र' to "/", 'ल' to "n", 'व' to "j",
        'श' to "z", 'ष' to "if", 'स' to ";", 'ह' to "x",
    )

    /** A consonant as the first part of a conjunct. The letters missing here have no half form. */
    private val HALF: Map<Char, String> = mapOf(
        'क' to "S", 'ख' to "V", 'ग' to "U", 'घ' to "£",
        'च' to "R", 'ज' to "H", 'झ' to "‰", 'ञ' to "~",
        'ण' to "0", 'त' to "T", 'थ' to "Y", 'ध' to "W", 'न' to "G",
        'प' to "K", 'फ' to "ˆ", 'ब' to "A", 'भ' to "E", 'म' to "D",
        'ल' to "N", 'व' to "J", 'श' to "Z", 'ष' to "i", 'स' to ":", 'ह' to "X",
    )

    /** A conjunct with a glyph of its own, and its half form where the font has one. */
    private class Ligature(val letters: String, val full: String, val half: String? = null)

    private val LIGATURES: List<Ligature> = listOf(
        Ligature("कष", "If", half = "I"),
        Ligature("जञ", "1", half = "¡"),
        Ligature("तर", "q"),
        Ligature("कर", "qm"),
        Ligature("दर", "›"),
        Ligature("शर", ">"),
        Ligature("धर", "„"),
        Ligature("फर", "k|m"),
        Ligature("तत", "Q"),
        Ligature("कत", "Qm"),
        Ligature("दद", "2"),
        Ligature("दध", "4"),
        Ligature("दय", "B"),
        Ligature("दम", "ß"),
        Ligature("दव", "å"),
        Ligature("दघ", "¢"),
        Ligature("टट", "§"),
        Ligature("टठ", "Ý"),
        Ligature("ठठ", "¶"),
        Ligature("डड", "•"),
        Ligature("डढ", "°"),
        Ligature("ङक", "Í"),
        Ligature("ङख", "Î"),
        Ligature("ङग", "Ë"),
        Ligature("ङघ", "‹"),
        Ligature("नन", "Ì"),
    )

    /** Vowel signs drawn on the stem of their letter, not beside it. */
    private const val SIGNS_ON_STEM = "ुूृेै"

    /** Round letters, which have no stem for the stroke of ्र. */
    private const val ROUND = "टठडढछङ"

    private val VOWELS: Map<Char, String> = mapOf(
        'अ' to "c", 'आ' to "cf", 'इ' to "O", 'ई' to "O{", 'उ' to "p", 'ऊ' to "pm", 'ऋ' to "C",
        'ए' to "P", 'ऐ' to "P]", 'ओ' to "cf]", 'औ' to "cf}", 'ऑ' to "cf‘", 'ऍ' to "P‘",
    )

    /** Vowel signs, nasal signs and the visarga as they are typed after their letter. */
    private val SIGN_KEYS: Map<Char, String> = mapOf(
        'ा' to "f", 'ि' to "l", 'ी' to "L", 'ु' to "'", 'ू' to "\"", 'ृ' to "[",
        'े' to "]", 'ै' to "}", 'ो' to "f]", 'ौ' to "f}", 'ॅ' to "‘", 'ॉ' to "f‘",
        'ँ' to "F", 'ं' to "+", 'ः' to "M", HALANT to "\\",
    )

    private const val DIGIT_KEYS = ")!@#$%^&*("

    /**
     * What the font can draw of the punctuation Unicode text uses, and the key that draws it.
     * Preeti has only round brackets, no bar and no underscore: those take the nearest thing it
     * has (a bracket, the danda, the dots of a form's blank) rather than the letter their own
     * key would draw.
     */
    private val MARK_KEYS: Map<Char, String> = mapOf(
        '।' to ".", '॥' to "..", 'ऽ' to "˜", 'ॐ' to "ç",
        '.' to "=", '?' to "<", '!' to "Û", ';' to "Ù", ':' to "M", '%' to "Ü",
        '/' to "÷", '+' to "±", '=' to "Ö", '(' to "-", ')' to "_", '-' to "–",
        '“' to "æ", '”' to "Æ", '‘' to "…", '’' to "Ú", '…' to "===",
        '[' to "-", ']' to "_", '{' to "-", '}' to "_", '|' to ".", '_' to "=",
    )

    private fun isDevanagari(c: Char): Boolean = c in '\u0900'..'\u097F'

    private fun isUnicodeNepali(c: Char): Boolean = isDevanagari(c) || c == ZWJ || c == ZWNJ

    private fun isConsonant(c: Char): Boolean = c in 'क'..'ह'

    private fun isVowelSign(c: Char): Boolean = c in 'ा'..'ौ'

    private fun isNasalOrVisarga(c: Char): Boolean = c == 'ँ' || c == 'ं' || c == 'ः'

    private fun isLatinLetter(c: Char): Boolean = c in 'a'..'z' || c in 'A'..'Z'

    private fun isLatinLetterOrDigit(c: Char): Boolean = isLatinLetter(c) || c in '0'..'9'

    private fun isLatinStart(c: Char): Boolean = isLatinLetter(c) || c in '0'..'9' || c == '@' || c == '#'

    /**
     * One syllable: its conjunct, the vowel sign and the nasal signs. Writes it in drawing order
     * and returns the index after it.
     */
    private fun syllable(text: String, from: Int, out: StringBuilder): Int {
        val letters = StringBuilder(4).append(text[from])
        var i = from + 1
        var eyelash = false
        var endsInHalant = false
        var wantsHalfForm = false
        while (i < text.length && text[i] == HALANT) {
            var next = i + 1
            val joiner = text.getOrNull(next)?.takeIf { it == ZWJ || it == ZWNJ }
            if (joiner != null) next++
            val joins = joiner != ZWNJ && next < text.length && isConsonant(text[next])
            if (!joins) {
                endsInHalant = true
                wantsHalfForm = joiner == ZWJ
                i = next
                break
            }
            // र्‍ is the र that keeps its own shape in front of य, as in गर्‍यो.
            if (joiner == ZWJ && letters.length == 1 && letters[0] == RA) eyelash = true
            letters.append(text[next])
            i = next + 1
        }
        var sign: Char? = null
        if (!endsInHalant && i < text.length && isVowelSign(text[i])) {
            sign = text[i]
            i++
        }
        val nasalsFrom = i
        while (!endsInHalant && i < text.length && isNasalOrVisarga(text[i])) i++
        val nasals = StringBuilder(2)
        for (n in nasalsFrom until i) nasals.append(SIGN_KEYS.getValue(text[n]))

        val reph = !eyelash && letters.length > 1 && letters[0] == RA
        val conjunct = if (reph || eyelash) letters.substring(1) else letters.toString()

        val keys = StringBuilder(8)
        if (eyelash) keys.append('¥')
        var frontAt = 0
        var endsInHalfForm = false
        when {
            conjunct == "र" && !reph && sign == 'ु' -> keys.append('?')
            conjunct == "र" && !reph && sign == 'ू' -> keys.append('¿')
            conjunct == "ह" && sign == 'ृ' -> keys.append('Å')
            else -> {
                val shape = conjunct(conjunct, wantsHalfForm, keys)
                frontAt = shape.frontAt
                endsInHalfForm = shape.endsInHalfForm
                // फ, झ, क्र and क्त end in the right half m. What is drawn on the stem (े, ु, a
                // nasal sign) is typed before it, or it would hang over the hook instead.
                val onStem = sign == null || sign in SIGNS_ON_STEM
                val hook = onStem && !endsInHalant && keys.endsWith(RIGHT_HALF)
                if (hook) keys.setLength(keys.length - 1)
                if (sign != null && sign != 'ि') keys.append(SIGN_KEYS[sign] ?: sign.toString())
                if (hook) {
                    keys.append(nasals).append(RIGHT_HALF)
                    nasals.setLength(0)
                }
            }
        }
        // ि is drawn in front of the conjunct, but behind a letter that stands apart with a halant.
        if (sign == 'ि') keys.insert(frontAt, SIGN_KEYS.getValue('ि'))
        out.append(keys)
        if (reph) out.append(REPH)
        if (endsInHalant && !endsInHalfForm) out.append('\\')
        out.append(nasals)
        return i
    }

    /**
     * How a conjunct came out.
     *
     * @property frontAt where in the keys a sign drawn in front of the conjunct belongs
     * @property endsInHalfForm the last letter is a half form, so no halant is owed after it
     */
    private class Shape(val frontAt: Int, val endsInHalfForm: Boolean)

    /**
     * The letters of one conjunct, first to last. Every letter but the last is a half form where
     * the font has one; a glyph for the whole conjunct is preferred to that.
     *
     * @param wantsHalfForm the text asks for the last letter as a half form too (halant and joiner)
     * @param out the keys of this syllable alone
     */
    private fun conjunct(letters: String, wantsHalfForm: Boolean, out: StringBuilder): Shape {
        // The start of the syllable's keys, in front of a र that keeps its shape too.
        var frontAt = 0
        var i = 0
        while (i < letters.length) {
            val left = letters.length - i
            val first = letters[i]
            if (left == 1) {
                val half = if (wantsHalfForm) HALF[first] else null
                out.append(half ?: full(first))
                return Shape(frontAt, half != null)
            }
            val ligature = LIGATURES.firstOrNull { letters.startsWith(it.letters, i) }
            val third = if (left == 3) letters[i + 2] else null
            when {
                // The rest is one glyph.
                ligature != null && left == 2 -> {
                    val half = if (wantsHalfForm) ligature.half else null
                    out.append(half ?: ligature.full)
                    return Shape(frontAt, half != null)
                }
                // The rest is a letter and the ्र that hangs from it.
                left == 2 && letters[i + 1] == RA -> {
                    out.append(full(first)).append(rakar(first))
                    return Shape(frontAt, false)
                }
                // The rest is a letter without a half form and the ्य that follows it.
                left == 2 && letters[i + 1] == YA && !HALF.containsKey(first) -> {
                    out.append(full(first)).append('Ø')
                    return Shape(frontAt, false)
                }
                ligature?.half != null -> {
                    out.append(ligature.half)
                    i += 2
                }
                // A glyph and the ्य after it, where the half form would leave a bare र or a
                // halant behind: त्र्य, द्ध्य.
                ligature != null && third == YA && (letters[i + 1] == RA || !HALF.containsKey(first)) -> {
                    out.append(ligature.full).append('Ø')
                    return Shape(frontAt, false)
                }
                ligature != null && third == RA && !HALF.containsKey(first) -> {
                    out.append(ligature.full).append(rakar(ligature.letters[1]))
                    return Shape(frontAt, false)
                }
                HALF.containsKey(first) -> {
                    out.append(HALF.getValue(first))
                    i++
                }
                // No half form at all: the letter and a halant under it.
                else -> {
                    out.append(full(first)).append('\\')
                    frontAt = out.length
                    i++
                }
            }
        }
        return Shape(frontAt, false)
    }

    /** The ्र that hangs below a round letter, or the stroke on the stem of any other. */
    private fun rakar(letter: Char): Char = if (letter in ROUND) '«' else '|'

    private fun full(letter: Char): String = FULL[letter] ?: letter.toString()

    /**
     * A run that starts on a Latin letter or figure: a word, an e-mail address or a link, with
     * signs only between its letters and figures. Kept as it is when it holds a letter.
     */
    private fun latin(text: String, from: Int, out: StringBuilder, lacking: MutableSet<Char>?): Int {
        val end = latinRunEnd(text, from)
        if (end == from) return other(text, from, out, lacking)
        var word = false
        for (i in from until end) if (isLatinLetter(text[i])) word = true
        if (word) {
            out.append(text, from, end)
        } else {
            // Figures only (a date, a phone number, a time): each sign as the font draws it.
            for (i in from until end) other(text, i, out, lacking)
        }
        return end
    }

    /** Where the Latin run that starts at [from] ends; [from] itself when none starts there. */
    private fun latinRunEnd(text: String, from: Int): Int {
        var start = from
        if (text[start] == '@' || text[start] == '#') start++
        var end = start
        while (end < text.length && isLatinLetterOrDigit(text[end])) end++
        if (end == start) return from
        while (true) {
            var next = end
            while (next < text.length && text[next] in LATIN_JOINTS) next++
            if (next == end || next == text.length || !isLatinLetterOrDigit(text[next])) return end
            end = next
            while (end < text.length && isLatinLetterOrDigit(text[end])) end++
        }
    }

    /** One character that is neither a consonant nor part of a Latin word. */
    private fun other(text: String, at: Int, out: StringBuilder, lacking: MutableSet<Char>?): Int {
        val c = text[at]
        val keys = VOWELS[c] ?: SIGN_KEYS[c] ?: MARK_KEYS[c]
        when {
            keys != null -> out.append(keys)
            c in '0'..'9' -> out.append(DIGIT_KEYS[c - '0'])
            c in '०'..'९' -> out.append(DIGIT_KEYS[c - '०'])
            // The joiners only shape a conjunct; alone they are nothing the font can draw.
            c == ZWJ || c == ZWNJ -> Unit
            c == '"' -> out.append(if (opensQuote(text, at)) 'æ' else 'Æ')
            c == '\'' -> out.append(if (opensQuote(text, at)) '…' else 'Ú')
            else -> {
                // Left as it is. Where the font has a glyph on this key, it is a different one
                // (the comma and the × are the two keys that draw themselves).
                if (lacking != null && isPreetiKey(c) && TO_UNICODE[c] != c.toString()) lacking += c
                out.append(c)
            }
        }
        return at + 1
    }

    private fun isPreetiKey(c: Char): Boolean = c == RIGHT_HALF || c == REPH || TO_UNICODE.containsKey(c)

    private fun opensQuote(text: String, at: Int): Boolean {
        val before = text.getOrNull(at - 1) ?: return true
        return before.isWhitespace() || before in "([{-–—/\"'“‘"
    }

    /** Signs that may stand between the letters and figures of an address or a link. */
    private const val LATIN_JOINTS = "@._-+/:&'=?%~#"

    /** Windows-1252 characters of the key table and the code each has when read as Latin-1. */
    private val LATIN1_TWINS: Map<Char, Char>
        get() = mapOf(
            '\u0084' to '„', '\u0085' to '…', '\u0088' to 'ˆ', '\u0089' to '‰', '\u008B' to '‹',
            '\u0091' to '‘', '\u0095' to '•', '\u0098' to '˜', '\u009B' to '›',
        )
}
