package com.shuddhatype.core.transliteration

/**
 * A lossy "sounds-like" key shared by Roman input and Devanagari dictionary words, so that the
 * many ways people spell Nepali in Latin letters land on the same dictionary entry:
 *
 *   "ramro", "raamro"           -> ramro  <- राम्रो
 *   "dhanyabad", "dhanyawaad"   -> dhanyabad <- धन्यवाद
 *   "cha", "chha", "xa"         -> c      <- छ
 *
 * Rules applied on both sides: vowel length is dropped (aa/a, ii/ee/i, uu/oo/u), retroflex and
 * dental merge (ट/त -> t), श/ष/स -> s, व/w/v -> b, च/छ/ch/chh/x -> c, फ/ph/f -> f, a medial
 * inherent vowel is spelled out, and a trailing "a" is dropped because chat spelling
 * is inconsistent about it.
 */
object PhoneticKey {

    fun fromRoman(input: CharSequence): String {
        val s = input.toString().lowercase()
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val consumed = when {
                s.startsWith("chh", i) -> out.append('c').let { 3 }
                s.startsWith("ch", i) -> out.append('c').let { 2 }
                s.startsWith("ksh", i) -> out.append("ks").let { 3 }
                s.startsWith("shh", i) -> out.append('s').let { 3 }
                s.startsWith("sh", i) -> out.append('s').let { 2 }
                s.startsWith("ph", i) -> out.append('f').let { 2 }
                s.startsWith("ee", i) -> out.append('i').let { 2 }
                s.startsWith("oo", i) -> out.append('u').let { 2 }
                s.startsWith("ou", i) -> out.append("au").let { 2 }
                c == 'x' -> out.append('c').let { 1 }
                c == 'w' || c == 'v' -> out.append('b').let { 1 }
                c == 'z' -> out.append('j').let { 1 }
                c == 'q' -> out.append('k').let { 1 }
                c in 'a'..'z' -> out.append(c).let { 1 }
                else -> 1 // digits, apostrophes, signs: not part of the sound key
            }
            i += consumed
        }
        return normalize(out)
    }

    fun fromDevanagari(input: CharSequence): String {
        val out = StringBuilder(input.length * 2)
        val n = input.length
        var i = 0
        while (i < n) {
            val c = input[i]
            when {
                Devanagari.isConsonant(c) -> {
                    var unitEnd = i
                    // ज्ञ is spelled "gy" in Nepali ("gyan" -> ज्ञान).
                    if (c == 'ज' && i + 2 < n && input[i + 1] == Devanagari.VIRAMA && input[i + 2] == 'ञ') {
                        out.append("gy")
                        unitEnd = i + 2
                    } else {
                        out.append(consonantKey(c))
                    }
                    var next = unitEnd + 1
                    if (next < n && input[next] == Devanagari.NUKTA) next++
                    when {
                        next >= n -> Unit
                        input[next] == Devanagari.VIRAMA -> next++
                        Devanagari.isVowelSign(input[next]) -> Unit
                        Devanagari.isConsonant(input[next]) || Devanagari.isNasalOrVisarga(input[next]) -> out.append('a')
                        else -> Unit
                    }
                    i = next
                    continue
                }
                Devanagari.isVowelSign(c) || Devanagari.isIndependentVowel(c) -> out.append(vowelKey(c))
                c == Devanagari.ANUSVARA -> if (i + 1 < n && Devanagari.isDevanagari(input[i + 1])) out.append('n')
                else -> Unit // chandrabindu, visarga, nukta, joiners, punctuation
            }
            i++
        }
        return normalize(out)
    }

    /** Collapses repeated vowels and drops a trailing "a" (but never empties the key). */
    private fun normalize(sb: StringBuilder): String {
        val out = StringBuilder(sb.length)
        for (c in sb) {
            if (c in VOWELS && out.isNotEmpty() && out.last() == c) continue
            out.append(c)
        }
        if (out.length > 1 && out.last() == 'a') out.setLength(out.length - 1)
        return out.toString()
    }

    private const val VOWELS = "aeiou"

    private fun consonantKey(c: Char): String = when (c) {
        'क', '\u0958' -> "k"
        'ख', '\u0959' -> "kh"
        'ग', '\u095A' -> "g"
        'घ' -> "gh"
        'ङ' -> "ng"
        'च', 'छ' -> "c"
        'ज', '\u095B' -> "j"
        'झ' -> "jh"
        'ञ', 'ण', 'न', '\u0929' -> "n"
        'ट', 'त' -> "t"
        'ठ', 'थ' -> "th"
        'ड', 'द', '\u095C' -> "d"
        'ढ', 'ध', '\u095D' -> "dh"
        'प' -> "p"
        'फ', '\u095E' -> "f"
        'ब', 'व' -> "b"
        'भ' -> "bh"
        'म' -> "m"
        'य', '\u095F' -> "y"
        'र', '\u0931' -> "r"
        'ल', 'ळ', '\u0934' -> "l"
        'श', 'ष', 'स' -> "s"
        'ह' -> "h"
        else -> ""
    }

    private fun vowelKey(c: Char): String = when (c) {
        'अ', 'आ', 'ा' -> "a"
        'इ', 'ई', 'ि', 'ी' -> "i"
        'उ', 'ऊ', 'ु', 'ू' -> "u"
        'ए', 'े', 'ॅ', 'ऍ' -> "e"
        'ऐ', 'ै' -> "ai"
        'ओ', 'ो', 'ॉ', 'ऑ' -> "o"
        'औ', 'ौ' -> "au"
        'ऋ', 'ृ', 'ॠ', 'ॄ' -> "ri"
        else -> ""
    }
}
