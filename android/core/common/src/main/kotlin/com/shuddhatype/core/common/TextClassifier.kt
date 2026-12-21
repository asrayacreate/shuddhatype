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
