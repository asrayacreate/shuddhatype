package com.shuddhatype.core.suggest

import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.transliteration.PhoneticKey

/**
 * Supplies the loaded lexicon for a language. Returns null while a list is still loading, so the
 * keyboard is usable (literal text and transliteration) from the very first keystroke.
 */
fun interface LexiconProvider {
    fun lexicon(language: InputLanguage): Lexicon?
}

object Lexicons {
    /** Builds the Nepali lexicon with phonetic keys for Roman lookup. */
    fun nepali(entries: Iterable<LexiconEntry>): Lexicon = Lexicon.build(entries) { entry ->
        buildList {
            add(PhoneticKey.fromDevanagari(entry.word))
            entry.romanAliases.forEach { add(PhoneticKey.fromRoman(it)) }
        }
    }

    /** English (or any Latin-script) lexicon: plain prefix lookup, lower-case words. */
    fun latin(entries: Iterable<LexiconEntry>): Lexicon =
        Lexicon.build(entries.map { it.copy(word = it.word.lowercase()) }, null)
}
