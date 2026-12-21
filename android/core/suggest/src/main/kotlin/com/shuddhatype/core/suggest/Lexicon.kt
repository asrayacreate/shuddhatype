package com.shuddhatype.core.suggest

import kotlin.math.ln

/** One dictionary word with its corpus frequency and optional extra Roman spellings. */
data class LexiconEntry(
    val word: String,
    val frequency: Int,
    /** Extra Roman spellings that should find this word ("kathmandu" for काठमाडौं). */
    val romanAliases: List<String> = emptyList(),
)

data class ScoredWord(val word: String, val frequency: Int) {
    val logFrequency: Double get() = ln(1.0 + frequency)
}

/**
 * Immutable, read-optimised word list. Built once on a background thread, then shared by every
 * keystroke without locks.
 *
 * - Prefix completion uses a sorted array and binary search (no per-node objects as in a trie,
 *   so a 100k-word list stays a few MB).
 * - Optional phonetic keys (Roman Nepali) map a sound-alike key to the words that share it.
 */
class Lexicon private constructor(
    private val words: Array<String>,
    private val frequencies: IntArray,
    private val keys: Array<String>,
    private val keyWordIndex: IntArray,
) {
    val size: Int get() = words.size

    fun frequency(word: String): Int {
        val i = words.binarySearch(word)
        return if (i >= 0) frequencies[i] else 0
    }

    operator fun contains(word: String): Boolean = words.binarySearch(word) >= 0

    /** Most frequent words starting with [prefix], the prefix itself included if it is a word. */
    fun completions(prefix: String, limit: Int): List<ScoredWord> {
        if (prefix.isEmpty() || limit <= 0) return emptyList()
        val from = lowerBound(words, prefix)
        val top = TopK(limit)
        var i = from
        var scanned = 0
        while (i < words.size && words[i].startsWith(prefix) && scanned < MAX_SCAN) {
            top.offer(i, frequencies[i])
            i++; scanned++
        }
        return top.result { ScoredWord(words[it], frequencies[it]) }
    }

    /** Words whose phonetic key equals [key], most frequent first. */
    fun byPhoneticKey(key: String, limit: Int): List<ScoredWord> = scanKeys(key, exact = true, limit)

    /** Words whose phonetic key starts with [keyPrefix] (completions while typing Roman). */
    fun byPhoneticPrefix(keyPrefix: String, limit: Int): List<ScoredWord> = scanKeys(keyPrefix, exact = false, limit)

    val hasPhoneticIndex: Boolean get() = keys.isNotEmpty()

    fun entries(): Sequence<ScoredWord> = words.indices.asSequence().map { ScoredWord(words[it], frequencies[it]) }

    private fun scanKeys(key: String, exact: Boolean, limit: Int): List<ScoredWord> {
        if (key.isEmpty() || keys.isEmpty() || limit <= 0) return emptyList()
        val from = lowerBound(keys, key)
        val top = TopK(limit)
        val seen = HashSet<Int>()
        var i = from
        var scanned = 0
        while (i < keys.size && scanned < MAX_SCAN) {
            val k = keys[i]
            if (exact) { if (k != key) break } else if (!k.startsWith(key)) break
            val w = keyWordIndex[i]
            if (seen.add(w)) top.offer(w, frequencies[w])
            i++; scanned++
        }
        return top.result { ScoredWord(words[it], frequencies[it]) }
    }

    /** Keeps the [k] highest-frequency indices seen; k is tiny so insertion is cheapest. */
    private class TopK(private val k: Int) {
        private val idx = IntArray(k)
        private val score = IntArray(k)
        private var n = 0

        fun offer(index: Int, s: Int) {
            if (n == k && s <= score[n - 1]) return
            var pos = if (n < k) n++ else k - 1
            while (pos > 0 && score[pos - 1] < s) {
                idx[pos] = idx[pos - 1]; score[pos] = score[pos - 1]; pos--
            }
            idx[pos] = index; score[pos] = s
        }

        fun <T> result(map: (Int) -> T): List<T> = List(n) { map(idx[it]) }
    }

    companion object {
        private const val MAX_SCAN = 50_000

        val EMPTY: Lexicon = build(emptyList(), null)

        /**
         * @param phoneticKeys returns the phonetic keys of an entry, or null for a lexicon
         *   without Roman lookup (English, Devanagari typing).
         */
        fun build(entries: Iterable<LexiconEntry>, phoneticKeys: ((LexiconEntry) -> Collection<String>)?): Lexicon {
            val merged = HashMap<String, LexiconEntry>()
            for (e in entries) {
                val w = e.word.trim()
                if (w.isEmpty()) continue
                val prev = merged[w]
                merged[w] = if (prev == null) e.copy(word = w) else prev.copy(
                    frequency = maxOf(prev.frequency, e.frequency),
                    romanAliases = (prev.romanAliases + e.romanAliases).distinct(),
                )
            }
            val sorted = merged.values.sortedBy { it.word }
            val words = Array(sorted.size) { sorted[it].word }
            val freqs = IntArray(sorted.size) { sorted[it].frequency }
            if (phoneticKeys == null) return Lexicon(words, freqs, emptyArray(), IntArray(0))

            val pairs = ArrayList<Pair<String, Int>>(sorted.size)
            sorted.forEachIndexed { index, entry ->
                phoneticKeys(entry).filter { it.isNotEmpty() }.distinct().forEach { pairs += it to index }
            }
            pairs.sortWith(compareBy<Pair<String, Int>> { it.first }.thenByDescending { freqs[it.second] })
            return Lexicon(
                words,
                freqs,
                Array(pairs.size) { pairs[it].first },
                IntArray(pairs.size) { pairs[it].second },
            )
        }

        private fun lowerBound(sorted: Array<String>, key: String): Int {
            var lo = 0
            var hi = sorted.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (sorted[mid] < key) lo = mid + 1 else hi = mid
            }
            return lo
        }
    }
}

/**
 * Reads the bundled TSV word lists: `word<TAB>frequency[<TAB>alias1,alias2]`.
 * Lines starting with `#` and malformed lines are skipped.
 */
object LexiconParser {
    fun parse(lines: Sequence<String>): List<LexiconEntry> = lines.mapNotNull { line ->
        if (line.isBlank() || line.startsWith("#")) return@mapNotNull null
        val cols = line.split('\t')
        val word = cols[0].trim()
        val freq = cols.getOrNull(1)?.trim()?.toIntOrNull() ?: return@mapNotNull null
        if (word.isEmpty() || freq < 0) return@mapNotNull null
        val aliases = cols.getOrNull(2)?.split(',')?.map { it.trim().lowercase() }?.filter { it.isNotEmpty() }.orEmpty()
        LexiconEntry(word, freq, aliases)
    }.toList()
}
