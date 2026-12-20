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
