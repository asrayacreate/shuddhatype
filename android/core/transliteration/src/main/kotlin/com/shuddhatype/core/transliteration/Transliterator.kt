package com.shuddhatype.core.transliteration

/** Converts typed text from one script to another. Implementations are pure and thread-safe. */
fun interface Transliterator {
    fun transliterate(input: CharSequence): String
}

data class TransliterationOptions(
    /** Type "." as the danda "।". */
    val purnaBiram: Boolean = true,
    /** Type 0-9 as ०-९. */
    val devanagariDigits: Boolean = false,
)

/**
 * Deterministic Roman Nepali to Devanagari conversion with longest-match tokenizing and
 * inherent-vowel (schwa) handling:
 *
 * - consonant + consonant joins with a halant: "namaste" -> नमस्ते
 * - consonant + "a" keeps the inherent vowel: "kamal" -> कमल
 * - a word-final bare consonant stays a full letter, as Nepali is written: "ghar" -> घर
 *
 * Runs in O(n) with no allocation beyond the output builder; safe on the main thread for
 * single words. Use a background dispatcher for whole paragraphs.
 */
class RomanToDevanagari(
    private val options: TransliterationOptions = TransliterationOptions(),
) : Transliterator {

    private companion object {
        val VOWEL_LIKE_CAPITALS = setOf('A', 'I', 'U', 'E', 'O', 'R', 'M', 'H')
    }

    override fun transliterate(input: CharSequence): String {
        val out = StringBuilder(input.length + 4)
        var afterConsonant = false
        var i = 0
        val n = input.length
        while (i < n) {
            val match = longestMatch(input, i)
            if (match == null) {
                val c = input[i]
                afterConsonant = false
                out.append(mapLiteral(c))
                i++
                continue
            }
            val (token, length) = match
            when (token) {
                is RomanToken.Consonant -> {
                    if (afterConsonant) out.append(Devanagari.VIRAMA)
                    out.append(token.text)
                    afterConsonant = true
                }
                is RomanToken.Vowel -> {
                    out.append(if (afterConsonant) token.sign else token.independent)
                    afterConsonant = false
                }
                is RomanToken.Sign -> {
                    out.append(token.text)
                    afterConsonant = false
                }
                RomanToken.Virama -> {
                    if (afterConsonant) out.append(Devanagari.VIRAMA)
                    afterConsonant = false
                }
            }
            i += length
        }
        return out.toString()
    }

    private fun mapLiteral(c: Char): Char = when {
        c == '.' && options.purnaBiram -> Devanagari.DANDA
        c == '|' -> Devanagari.DANDA
        c in '0'..'9' && options.devanagariDigits -> Devanagari.toDevanagariDigit(c)
        else -> c
    }

    /**
     * Upper-case letters without a rule of their own behave like lower-case ones, and a
     * capitalised word start such as "Ramro" or "Aama" is read as lower case, so a
     * sentence-initial capital never turns into ऋ or ं. Consonant capitals (T, D, N ...) keep
     * their retroflex meaning everywhere.
     */
    private fun firstChar(input: CharSequence, i: Int): Char {
        val raw = input[i]
        if (!raw.isUpperCase()) return raw
        if (raw !in RomanScheme.caseSensitiveStarts) return raw.lowercaseChar()
        val atWordStart = i == 0 || !input[i - 1].isLetter()
        val nextIsLower = i + 1 < input.length && input[i + 1].isLowerCase()
        return if (atWordStart && nextIsLower && raw in VOWEL_LIKE_CAPITALS) raw.lowercaseChar() else raw
    }

    private fun longestMatch(input: CharSequence, start: Int): Pair<RomanToken, Int>? {
        var node = RomanScheme.root
        var best: RomanToken? = null
        var bestLength = 0
        var i = start
        while (i < input.length) {
            val c = if (i == start) firstChar(input, i) else input[i]
            val next = node.children[c]
                ?: if (i > start && c.isUpperCase()) node.children[c.lowercaseChar()] else null
            next ?: break
            node = next
            i++
            node.token?.let { best = it; bestLength = i - start }
        }
        return best?.let { it to bestLength }
    }
}
