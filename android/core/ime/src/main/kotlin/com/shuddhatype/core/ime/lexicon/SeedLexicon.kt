package com.shuddhatype.core.ime.lexicon

import android.content.res.AssetManager
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.gesture.GlideWord
import com.shuddhatype.core.suggest.Lexicon
import com.shuddhatype.core.suggest.LexiconEntry
import com.shuddhatype.core.suggest.LexiconParser
import com.shuddhatype.core.suggest.LexiconProvider
import com.shuddhatype.core.suggest.Lexicons
import com.shuddhatype.core.transliteration.CasualRomanizer

/** Turns word lists into the words glide typing can recognise. Pure, so it is unit-tested. */
object GlideWords {
    private const val MIN_LENGTH = 2

    /** One entry per Roman spelling of a Nepali word: the path is drawn in Roman, the word comes out in Devanagari. */
    fun nepali(entries: Iterable<LexiconEntry>): List<GlideWord> = entries.flatMap { entry ->
        (listOf(CasualRomanizer.romanize(entry.word)) + entry.romanAliases)
            .map(String::lowercase)
            .filter(::isGlidable)
            .distinct()
            .map { spelling -> GlideWord(entry.word, spelling, entry.frequency) }
    }

    fun english(entries: Iterable<LexiconEntry>): List<GlideWord> = entries
        .map { it.copy(word = it.word.lowercase()) }
        .filter { isGlidable(it.word) }
        .map { GlideWord(it.word, it.word, it.frequency) }

    private fun isGlidable(spelling: String) = spelling.length >= MIN_LENGTH && spelling.all { it in 'a'..'z' }
}

/**
 * The word lists shipped inside the app. Loaded once in the background; until then [lexicon]
 * returns null and the keyboard still types and converts by rule.
 */
class SeedLexicons(private val assets: AssetManager) : LexiconProvider {
    @Volatile private var nepali: Lexicon? = null
    @Volatile private var english: Lexicon? = null
    @Volatile private var nepaliGlide: List<GlideWord> = emptyList()
    @Volatile private var englishGlide: List<GlideWord> = emptyList()

    override fun lexicon(language: InputLanguage): Lexicon? =
        if (language == InputLanguage.ENGLISH) english else nepali

    fun glideWords(language: InputLanguage): List<GlideWord> = when (language) {
        InputLanguage.ENGLISH -> englishGlide
        InputLanguage.NEPALI_ROMAN -> nepaliGlide
        InputLanguage.NEPALI_DEVANAGARI -> emptyList()
    }

    /** Reads the lists from disk. Blocking: call from a background dispatcher. */
    fun load() {
        val ne = read(NEPALI_ASSET)
        nepali = Lexicons.nepali(ne)
        nepaliGlide = GlideWords.nepali(ne)
        val en = read(ENGLISH_ASSET)
        english = Lexicons.latin(en)
        englishGlide = GlideWords.english(en)
    }

    private fun read(path: String): List<LexiconEntry> =
        assets.open(path).bufferedReader(Charsets.UTF_8).useLines { LexiconParser.parse(it) }

    companion object {
        const val NEPALI_ASSET = "lexicon/ne.tsv"
        const val ENGLISH_ASSET = "lexicon/en.tsv"
    }
}
