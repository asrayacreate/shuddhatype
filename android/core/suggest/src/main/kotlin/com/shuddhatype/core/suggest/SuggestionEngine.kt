package com.shuddhatype.core.suggest

import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.transliteration.PhoneticKey
import com.shuddhatype.core.transliteration.Transliterator

/**
 * Turns what is being typed into ranked suggestions. Pure CPU work with no I/O: run it on a
 * background dispatcher and cancel stale requests (see the IME's suggestion pipeline).
 */
interface SuggestionEngine {
    fun suggest(request: SuggestionRequest): SuggestionResult

    fun predictNext(previousWord: String, language: InputLanguage, personalization: Boolean, limit: Int): List<Suggestion>

    /**
     * The user's shortcut that [typed] stands for, if there is one. A shortcut is not a guess
     * but a rule the user wrote, so it can be asked for without any of the ranking above: a
     * plain lookup, cheap enough for every key.
     */
    fun shortcut(typed: String): Shortcut? = null
}

/**
 * Ranking, in log space so the terms add up:
 *
 *   score = ln(1 + dictionary frequency)
 *         + match bonus (exact sound-alike match beats a completion)
 *         + personal weight * ln(1 + decayed personal count)
 *         + bigram weight * ln(1 + decayed count of "previous word -> this word")
 *
 * The personal terms are skipped when personalization is off (incognito, sensitive fields).
 */
class DefaultSuggestionEngine(
    private val lexicons: LexiconProvider,
    private val romanToDevanagari: Transliterator,
    private val personal: PersonalModel,
    private val shortcuts: ShortcutIndex,
) : SuggestionEngine {

    override fun suggest(request: SuggestionRequest): SuggestionResult {
        val typed = request.composing
        if (typed.isEmpty()) return SuggestionResult.EMPTY
        val ranked = when (request.language) {
            InputLanguage.NEPALI_ROMAN -> romanNepali(request)
            InputLanguage.ENGLISH -> english(request)
            InputLanguage.NEPALI_DEVANAGARI -> devanagari(request)
        }
        return withShortcuts(request, ranked)
    }

    override fun shortcut(typed: String): Shortcut? = shortcuts.match(typed).firstOrNull()

    override fun predictNext(
        previousWord: String,
        language: InputLanguage,
        personalization: Boolean,
        limit: Int,
    ): List<Suggestion> {
        if (!personalization || previousWord.isEmpty()) return emptyList()
        return personal.nextWords(previousWord, limit)
            .filter { (word, _) -> word.isNotEmpty() && scriptMatches(word, language) }
            .map { (word, score) -> Suggestion(word, SuggestionKind.NEXT_WORD, score) }
    }

    private fun romanNepali(request: SuggestionRequest): SuggestionResult {
        val typed = request.composing
        val lexicon = lexicons.lexicon(InputLanguage.NEPALI_ROMAN)
        val key = PhoneticKey.fromRoman(typed)
        val literal = romanToDevanagari.transliterate(typed)
        val pool = Pool(request)

        lexicon?.byPhoneticKey(key, EXACT_LIMIT)?.forEach { w ->
            pool.add(w.word, SuggestionKind.DICTIONARY, w.logFrequency + EXACT_BONUS + if (w.word == literal) SPELLING_BONUS else 0.0)
        }
        if (request.personalization && key.isNotEmpty()) {
            personal.romanChoicesFor(key).forEach { (word, score) ->
                pool.add(word, SuggestionKind.DICTIONARY, (lexicon?.frequency(word)?.let { ln1p(it) } ?: 0.0) + EXACT_BONUS + CHOICE_WEIGHT * score)
            }
        }
        // The literal conversion is always offered; it wins only when nothing better matches.
        val literalFreq = lexicon?.frequency(literal) ?: 0
        pool.add(literal, SuggestionKind.TRANSLITERATION, if (literalFreq > 0) ln1p(literalFreq) + EXACT_BONUS + SPELLING_BONUS else LITERAL_BASE)

        if (key.length >= MIN_COMPLETION_KEY) {
            lexicon?.byPhoneticPrefix(key, COMPLETION_LIMIT)?.forEach { w ->
                pool.add(w.word, SuggestionKind.COMPLETION, w.logFrequency * COMPLETION_FACTOR)
            }
        }
        // Roman text itself, for English words typed in Nepali mode ("ok", "hello").
        pool.add(typed, SuggestionKind.LITERAL, ROMAN_LITERAL_BASE)

        return pool.result(defaultSelector = { s ->
            if (!request.autoCorrect) s.kind == SuggestionKind.TRANSLITERATION
            else s.kind == SuggestionKind.DICTIONARY || s.kind == SuggestionKind.TRANSLITERATION
        })
    }

    private fun english(request: SuggestionRequest): SuggestionResult {
        val typed = request.composing
        val lower = typed.lowercase()
        val lexicon = lexicons.lexicon(InputLanguage.ENGLISH)
        val capitalized = typed.first().isUpperCase()
        fun cased(w: String) = if (capitalized) w.replaceFirstChar { it.uppercaseChar() } else w
        val pool = Pool(request)

        val exactFreq = lexicon?.frequency(lower) ?: 0
        val known = exactFreq > 0 || personal.wordScore(lower) > 0 || personal.wordScore(typed) > 0
        pool.add(typed, SuggestionKind.LITERAL, if (known) ln1p(exactFreq) + EXACT_BONUS else LITERAL_BASE)

        lexicon?.completions(lower, COMPLETION_LIMIT)?.forEach { w ->
            if (w.word != lower) pool.add(cased(w.word), SuggestionKind.COMPLETION, w.logFrequency * COMPLETION_FACTOR)
        }
        if (request.personalization) {
            personal.wordsWithPrefix(lower, COMPLETION_LIMIT).forEach { (w, s) ->
                if (w != lower) pool.add(cased(w), SuggestionKind.COMPLETION, CHOICE_WEIGHT * s)
            }
        }
        if (!known && lexicon != null && lower.length >= MIN_CORRECTION_LENGTH) {
            EditCandidates.distanceOne(lower).forEach { candidate ->
                val f = lexicon.frequency(candidate)
                if (f > 0) pool.add(cased(candidate), SuggestionKind.CORRECTION, ln1p(f) + CORRECTION_BONUS)
            }
        }
        return pool.result(defaultSelector = { s ->
            s.kind == SuggestionKind.LITERAL || (request.autoCorrect && !known && s.kind == SuggestionKind.CORRECTION)
        })
    }

    private fun devanagari(request: SuggestionRequest): SuggestionResult {
        val typed = request.composing
        val lexicon = lexicons.lexicon(InputLanguage.NEPALI_DEVANAGARI)
        val pool = Pool(request)
        pool.add(typed, SuggestionKind.LITERAL, (lexicon?.frequency(typed)?.let(::ln1p) ?: 0.0) + EXACT_BONUS)
        lexicon?.completions(typed, COMPLETION_LIMIT)?.forEach { w ->
            if (w.word != typed) pool.add(w.word, SuggestionKind.COMPLETION, w.logFrequency * COMPLETION_FACTOR)
        }
        if (request.personalization) {
            personal.wordsWithPrefix(typed, COMPLETION_LIMIT).forEach { (w, s) ->
                if (w != typed) pool.add(w, SuggestionKind.COMPLETION, CHOICE_WEIGHT * s)
            }
        }
        return pool.result(defaultSelector = { it.kind == SuggestionKind.LITERAL })
    }

    private fun withShortcuts(request: SuggestionRequest, result: SuggestionResult): SuggestionResult {
        if (!request.shortcuts) return result
        val matches = shortcuts.match(request.composing)
        if (matches.isEmpty()) return result
        val extra = matches.map { Suggestion(it.expansion, SuggestionKind.SHORTCUT, Double.MAX_VALUE, it.id) }
        val items = (extra + result.items).take(request.limit + extra.size)
        return SuggestionResult(items, result.defaultIndex?.plus(extra.size))
    }

    /** Collects candidates, keeps the best score per text, adds personal and bigram terms. */
    private inner class Pool(private val request: SuggestionRequest) {
        private val best = LinkedHashMap<String, Suggestion>()

        fun add(text: String, kind: SuggestionKind, base: Double) {
            if (text.isEmpty()) return
            var score = base
            if (request.personalization && kind != SuggestionKind.LITERAL) {
                score += PERSONAL_WEIGHT * personal.wordScore(text) + BIGRAM_WEIGHT * personal.bigramScore(request.previousWord, text)
            }
            val existing = best[text]
            if (existing == null || existing.score < score) {
                // Keep the more specific kind when a word arrives twice (dictionary beats completion).
                val keptKind = if (existing != null && existing.kind.ordinal < kind.ordinal && existing.kind != SuggestionKind.LITERAL) existing.kind else kind
                best[text] = Suggestion(text, keptKind, score)
            }
        }

        fun result(defaultSelector: (Suggestion) -> Boolean): SuggestionResult {
            val items = best.values.sortedByDescending { it.score }.take(request.limit)
            val index = items.indexOfFirst(defaultSelector).takeIf { it >= 0 }
            return SuggestionResult(items, index)
        }
    }

    private fun scriptMatches(word: String, language: InputLanguage): Boolean {
        val devanagari = word.any { it in '\u0900'..'\u097F' }
        return if (language == InputLanguage.ENGLISH) !devanagari else true
    }

    private fun ln1p(f: Int): Double = kotlin.math.ln(1.0 + f)

    private companion object {
        const val EXACT_BONUS = 3.0
        const val SPELLING_BONUS = 1.0
        const val LITERAL_BASE = 0.5
        const val ROMAN_LITERAL_BASE = 0.1
        const val COMPLETION_FACTOR = 0.6
        const val CORRECTION_BONUS = 1.0
        const val PERSONAL_WEIGHT = 1.5
        const val CHOICE_WEIGHT = 2.0
        const val BIGRAM_WEIGHT = 1.0
        const val EXACT_LIMIT = 6
        const val COMPLETION_LIMIT = 6
        const val MIN_COMPLETION_KEY = 2
        const val MIN_CORRECTION_LENGTH = 3
    }
}

/** Single-edit spelling variants (Norvig): deletes, transposes, replaces, inserts over a-z. */
internal object EditCandidates {
    private const val ALPHABET = "abcdefghijklmnopqrstuvwxyz"

    fun distanceOne(word: String): Set<String> {
        if (word.length > 24) return emptySet()
        val out = HashSet<String>(word.length * 54 + 25)
        for (i in 0..word.length) {
            val left = word.substring(0, i)
            val right = word.substring(i)
            if (right.isNotEmpty()) out += left + right.substring(1)
            if (right.length > 1) out += left + right[1] + right[0] + right.substring(2)
            for (c in ALPHABET) {
                if (right.isNotEmpty()) out += left + c + right.substring(1)
                out += left + c + right
            }
        }
        out.remove(word)
        return out
    }
}
