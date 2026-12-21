package com.shuddhatype.core.common

/** Small, allocation-free helpers about scripts and token shapes. */
object TextClassifier {
    private const val DEVANAGARI_START = '\u0900'
    private const val DEVANAGARI_END = '\u097F'

    fun isDevanagari(c: Char): Boolean = c in DEVANAGARI_START..DEVANAGARI_END

    fun containsDevanagari(text: CharSequence): Boolean = text.any(::isDevanagari)

    fun isLatinLetter(c: Char): Boolean = c in 'a'..'z' || c in 'A'..'Z'

    /** A character that belongs inside a word for suggestion purposes. */
    fun isWordChar(c: Char): Boolean =
        isLatinLetter(c) || isDevanagari(c) || c == '\'' || c == '\u200C' || c == '\u200D'

    private const val ZERO_WIDTH_JOINER = 0x200D
    private const val PICTURE_STYLE = 0xFE0F
    private const val KEYCAP = 0x20E3

    /** Signs that are emoji although they sit among ordinary punctuation and letters. */
    private val LONE_PICTURES = intArrayOf(0x00A9, 0x00AE, 0x203C, 0x2049, 0x2122, 0x2139, 0x3030, 0x303D, 0x3297, 0x3299)

    /** True for a code point that is drawn as a picture: an emoji, a flag letter, a dingbat. */
    fun isPictograph(codePoint: Int): Boolean =
        codePoint in 0x1F000..0x1FAFF || codePoint in 0x2190..0x2BFF || codePoint in LONE_PICTURES

    /** The invisible glue of an emoji: it joins or styles pictures and is nothing by itself. */
    private fun isPictureGlue(codePoint: Int): Boolean =
        codePoint == ZERO_WIDTH_JOINER || codePoint == PICTURE_STYLE || codePoint == KEYCAP || codePoint in 0xE0020..0xE007F

    /**
     * True when [text] is pictures and nothing else: one emoji or a few in a row. A letter, a
     * digit, a blank or a punctuation mark anywhere makes it false, so text a person typed can
     * never pass for an emoji.
     */
    fun isEmoji(text: CharSequence): Boolean {
        var pictures = 0
        var i = 0
        while (i < text.length) {
            val codePoint = Character.codePointAt(text, i)
            when {
                isPictograph(codePoint) -> pictures++
                !isPictureGlue(codePoint) -> return false
            }
            i += Character.charCount(codePoint)
        }
        return pictures > 0
    }

    private fun isFlagLetter(codePoint: Int): Boolean = codePoint in 0x1F1E6..0x1F1FF

    private fun isSkinTone(codePoint: Int): Boolean = codePoint in 0x1F3FB..0x1F3FF

    private fun isTag(codePoint: Int): Boolean = codePoint in 0xE0020..0xE007F

    /**
     * How many UTF-16 units one backspace takes off the end of [before]: one code point, or the
     * whole emoji when the text ends in one. An emoji is often several code points (a heart and
     * its colour mark, two flag letters, a family held together by joiners); taking only the
     * last of them would leave half a picture behind. Devanagari is left as Android has it: one
     * sign at a time.
     */
    fun backspaceLength(before: CharSequence): Int {
        val end = before.length
        if (end == 0) return 0
        val last = Character.codePointBefore(before, end)
        val one = Character.charCount(last)
        if (isFlagLetter(last)) {
            // A flag is two letters. Counting back tells whether the last letter closes a flag.
            var letters = 0
            var i = end
            while (i > 0) {
                val codePoint = Character.codePointBefore(before, i)
                if (!isFlagLetter(codePoint)) break
                letters++
                i -= Character.charCount(codePoint)
            }
            return if (letters % 2 == 0) 2 * one else one
        }
        var start = pictureStart(before, end)
        if (start == end) return one
        while (start > 1 && before[start - 1].code == ZERO_WIDTH_JOINER) {
            val previous = pictureStart(before, start - 1)
            if (previous == start - 1) break
            start = previous
        }
        return end - start
    }

    /**
     * Where the picture that ends at [end] begins, counting its style mark, skin tone, keycap
     * or region tags; [end] itself when no picture ends there.
     */
    private fun pictureStart(text: CharSequence, end: Int): Int {
        var i = end
        while (i > 1 && isTag(Character.codePointBefore(text, i))) i -= 2
        if (text[i - 1].code == KEYCAP) {
            var j = i - 1
            if (j > 0 && text[j - 1].code == PICTURE_STYLE) j--
            return if (j > 0 && (text[j - 1] in '0'..'9' || text[j - 1] == '#' || text[j - 1] == '*')) j - 1 else end
        }
        if (i > 1 && text[i - 1].code == PICTURE_STYLE) i--
        val codePoint = Character.codePointBefore(text, i)
        val own = i - Character.charCount(codePoint)
        if (!isPictograph(codePoint)) return end
        if (isSkinTone(codePoint) && own > 0) {
            val base = Character.codePointBefore(text, own)
            if (isPictograph(base) && !isSkinTone(base)) return own - Character.charCount(base)
        }
        return own
    }

    private val EMAIL = Regex("""[^\s@]+@[^\s@]+\.[^\s@]+""")
    private val URL = Regex("""(?i)\b(?:https?://|www\.)\S+""")

    /**
     * True for tokens the keyboard must never learn or send for translation even in normal
     * fields: e-mail addresses, links, and anything with digits that looks like a code, an OTP,
     * a card or phone number.
     */
    fun looksSensitive(token: CharSequence): Boolean {
        if (token.isEmpty()) return false
        val s = token.toString()
        if (EMAIL.containsMatchIn(s) || URL.containsMatchIn(s)) return true
        var digits = 0
        for (c in s) if (c.isDigit()) digits++
        // OTPs, PINs, phone and card numbers have 4+ digits; short mixed codes ("ab12", "x9k2")
        // are mostly digits. Plain small numbers ("5", "25") in a sentence are not sensitive.
        return digits >= 4 || (s.length >= 4 && digits >= 2 && digits * 2 >= s.length)
    }
}
