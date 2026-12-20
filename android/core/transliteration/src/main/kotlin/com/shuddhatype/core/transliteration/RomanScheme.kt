package com.shuddhatype.core.transliteration

/**
 * The Roman Nepali spelling scheme: which Latin letter sequences make which Devanagari units.
 *
 * Lower-case follows how Nepali is typed in chat ("namaste", "garchu", "xa"); a few upper-case
 * letters reach characters chat spelling cannot (T = ट, D = ड, N = ण, A = आ, M = ं ...).
 * Ambiguous spellings ("ramro", "dhanyabad", "cha") are resolved by the dictionary in
 * the suggestion engine, not here: this layer is deterministic and dictionary-free.
 */
internal sealed interface RomanToken {
    /** A consonant or a fixed conjunct; it may take a vowel sign afterwards. */
    data class Consonant(val text: String) : RomanToken

    /** A vowel; [sign] is the matra used after a consonant ("" for the inherent a). */
    data class Vowel(val independent: String, val sign: String) : RomanToken

    /** Anusvara, chandrabindu or visarga: closes the syllable with the inherent vowel. */
    data class Sign(val text: String) : RomanToken

    /** Forces a halant on the previous consonant. */
    data object Virama : RomanToken
}

internal object RomanScheme {

    private val vowels: List<Pair<List<String>, RomanToken.Vowel>> = listOf(
        listOf("a") to RomanToken.Vowel("अ", ""),
        listOf("aa", "A") to RomanToken.Vowel("आ", "ा"),
        listOf("i") to RomanToken.Vowel("इ", "ि"),
        listOf("ii", "ee", "I") to RomanToken.Vowel("ई", "ी"),
        listOf("u") to RomanToken.Vowel("उ", "ु"),
        listOf("uu", "oo", "U") to RomanToken.Vowel("ऊ", "ू"),
        listOf("e") to RomanToken.Vowel("ए", "े"),
        listOf("ai", "E") to RomanToken.Vowel("ऐ", "ै"),
        listOf("o") to RomanToken.Vowel("ओ", "ो"),
        listOf("au", "ou", "O") to RomanToken.Vowel("औ", "ौ"),
        listOf("R", "Ri", "RRi") to RomanToken.Vowel("ऋ", "ृ"),
    )

    private val consonants: List<Pair<List<String>, String>> = listOf(
        listOf("k", "q") to "क",
        listOf("kh") to "ख",
        listOf("g") to "ग",
        listOf("gh") to "घ",
        listOf("NG") to "ङ",
        listOf("c", "ch") to "च",
        listOf("chh", "Ch", "x") to "छ",
        listOf("j", "z") to "ज",
        listOf("jh") to "झ",
        listOf("NY") to "ञ",
        listOf("T") to "ट",
        listOf("Th", "TH") to "ठ",
        listOf("D") to "ड",
        listOf("Dh", "DH") to "ढ",
        listOf("N") to "ण",
        listOf("t") to "त",
        listOf("th") to "थ",
        listOf("d") to "द",
        listOf("dh") to "ध",
        listOf("n") to "न",
        listOf("p") to "प",
        listOf("ph", "f") to "फ",
        listOf("b") to "ब",
        listOf("bh") to "भ",
        listOf("m") to "म",
        listOf("y") to "य",
        listOf("r") to "र",
        listOf("l") to "ल",
        listOf("w", "v") to "व",
        listOf("sh", "S") to "श",
        listOf("Sh", "SH", "shh") to "ष",
        listOf("s") to "स",
        listOf("h") to "ह",
        listOf("ksh", "X") to "क्ष",
        listOf("GY", "jny") to "ज्ञ",
    )

    private val signs: List<Pair<List<String>, String>> = listOf(
        listOf("M") to "ं",
        listOf("~") to "ँ",
        listOf("H") to "ः",
    )

    class Node {
        val children = HashMap<Char, Node>(4)
        var token: RomanToken? = null
    }

    val root: Node = Node().also { root ->
        fun add(key: String, token: RomanToken) {
            var node = root
            for (ch in key) node = node.children.getOrPut(ch) { Node() }
            check(node.token == null) { "Duplicate roman rule: $key" }
            node.token = token
        }
        vowels.forEach { (keys, token) -> keys.forEach { add(it, token) } }
        consonants.forEach { (keys, text) -> keys.forEach { add(it, RomanToken.Consonant(text)) } }
        signs.forEach { (keys, text) -> keys.forEach { add(it, RomanToken.Sign(text)) } }
        add("_", RomanToken.Virama)
    }

    /** First characters that have a rule of their own in upper case; others are lower-cased. */
    val caseSensitiveStarts: Set<Char> = root.children.keys.filter { it.isUpperCase() }.toSet()
}
