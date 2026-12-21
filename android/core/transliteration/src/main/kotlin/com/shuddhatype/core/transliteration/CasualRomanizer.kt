package com.shuddhatype.core.transliteration

/**
 * Spells a Devanagari word the way Nepali is commonly typed in chat ("राम्रो" -> "ramro",
 * "हुन्छ" -> "huncha"). Used to build glide-typing templates and Roman labels for Nepali words.
 */
object CasualRomanizer {

    fun romanize(word: CharSequence): String {
        val out = StringBuilder(word.length * 2)
        val n = word.length
        var i = 0
        var syllables = 0
        while (i < n) {
            val c = word[i]
            when {
                Devanagari.isConsonant(c) -> {
                    var unitEnd = i
                    if (c == 'ज' && i + 2 < n && word[i + 1] == Devanagari.VIRAMA && word[i + 2] == 'ञ') {
                        out.append("gy")
                        unitEnd = i + 2
                    } else {
                        out.append(consonant(c))
                    }
                    var next = unitEnd + 1
                    if (next < n && word[next] == Devanagari.NUKTA) next++
                    val clusterBefore = i > 0 && word[i - 1] == Devanagari.VIRAMA
                    when {
                        next < n && word[next] == Devanagari.VIRAMA -> next++
                        next < n && Devanagari.isVowelSign(word[next]) -> Unit
                        next < n && (Devanagari.isConsonant(word[next]) || Devanagari.isNasalOrVisarga(word[next])) -> {
                            out.append('a'); syllables++
                        }
                        // Final consonant: Nepali drops the vowel ("ghar"), except after a
                        // cluster or in one-letter words where it is pronounced ("huncha", "cha").
                        next >= n || !Devanagari.isDevanagari(word[next]) ->
                            if (clusterBefore || syllables == 0) out.append('a')
                    }
                    i = next
                    continue
                }
                Devanagari.isVowelSign(c) || Devanagari.isIndependentVowel(c) -> {
                    out.append(vowel(c)); syllables++
                }
                c == Devanagari.ANUSVARA -> if (i + 1 < n && Devanagari.isDevanagari(word[i + 1])) out.append('n')
            }
            i++
        }
        return out.toString()
    }

    private fun consonant(c: Char): String = when (c) {
        'क', '\u0958' -> "k"; 'ख', '\u0959' -> "kh"; 'ग', '\u095A' -> "g"; 'घ' -> "gh"; 'ङ' -> "ng"
        'च' -> "ch"; 'छ' -> "ch"; 'ज', '\u095B' -> "j"; 'झ' -> "jh"; 'ञ' -> "n"
        'ट' -> "t"; 'ठ' -> "th"; 'ड', '\u095C' -> "d"; 'ढ', '\u095D' -> "dh"; 'ण' -> "n"
        'त' -> "t"; 'थ' -> "th"; 'द' -> "d"; 'ध' -> "dh"; 'न' -> "n"
        'प' -> "p"; 'फ', '\u095E' -> "ph"; 'ब' -> "b"; 'भ' -> "bh"; 'म' -> "m"
        'य', '\u095F' -> "y"; 'र' -> "r"; 'ल', 'ळ' -> "l"; 'व' -> "b"
        'श', 'ष' -> "sh"; 'स' -> "s"; 'ह' -> "h"
        else -> ""
    }

    private fun vowel(c: Char): String = when (c) {
        'अ', 'आ', 'ा' -> "a"
        'इ', 'ई', 'ि', 'ी' -> "i"
        'उ', 'ऊ', 'ु', 'ू' -> "u"
        'ए', 'े' -> "e"
        'ऐ', 'ै' -> "ai"
        'ओ', 'ो' -> "o"
        'औ', 'ौ' -> "au"
        'ऋ', 'ृ' -> "ri"
        else -> ""
    }
}
