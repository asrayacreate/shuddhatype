package com.shuddhatype.core.transliteration

/** Code points and character classes of the Devanagari block used by the engines. */
object Devanagari {
    const val CHANDRABINDU = '\u0901'
    const val ANUSVARA = '\u0902'
    const val VISARGA = '\u0903'
    const val NUKTA = '\u093C'
    const val AVAGRAHA = '\u093D'
    const val VIRAMA = '\u094D'
    const val DANDA = '\u0964'
    const val DOUBLE_DANDA = '\u0965'
    const val ZWNJ = '\u200C'
    const val ZWJ = '\u200D'

    fun isConsonant(c: Char): Boolean = c in '\u0915'..'\u0939' || c in '\u0958'..'\u095F'

    fun isIndependentVowel(c: Char): Boolean = c in '\u0904'..'\u0914' || c == '\u0960' || c == '\u0961'

    /** Matras (vowel signs) that follow a consonant. */
    fun isVowelSign(c: Char): Boolean = c in '\u093E'..'\u094C' || c == '\u0962' || c == '\u0963' || c in '\u0955'..'\u0957'

    fun isNasalOrVisarga(c: Char): Boolean = c == CHANDRABINDU || c == ANUSVARA || c == VISARGA

    fun isDevanagari(c: Char): Boolean = c in '\u0900'..'\u097F'

    fun toDevanagariDigit(c: Char): Char = if (c in '0'..'9') '\u0966' + (c - '0') else c

    fun toLatinDigit(c: Char): Char = if (c in '\u0966'..'\u096F') '0' + (c - '\u0966') else c
}
