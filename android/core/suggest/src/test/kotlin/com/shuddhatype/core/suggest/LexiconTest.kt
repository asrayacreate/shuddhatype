package com.shuddhatype.core.suggest

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.transliteration.PhoneticKey
import org.junit.Test

class LexiconTest {
    private val lexicon = TestLexicons.english

    @Test fun completionsAreSortedByFrequency() {
        assertThat(lexicon.completions("the", 5).map { it.word }).containsExactly("the", "then").inOrder()
        assertThat(lexicon.completions("hel", 1).map { it.word }).containsExactly("hello")
    }

    @Test fun frequencyAndContains() {
        assertThat(lexicon.frequency("world")).isEqualTo(2_000)
        assertThat("nope" in lexicon).isFalse()
    }

    @Test fun phoneticLookupFindsAliases() {
        val key = PhoneticKey.fromRoman("kathmandu")
        assertThat(TestLexicons.nepali.byPhoneticKey(key, 3).map { it.word }).contains("काठमाडौं")
    }

    @Test fun parserSkipsCommentsAndBadLines() {
        val entries = LexiconParser.parse(
            sequenceOf("# comment", "", "नमस्ते\t500\tnamaskar, namaste", "broken", "word\tx", "राम्रो\t900"),
        )
        assertThat(entries.map { it.word }).containsExactly("नमस्ते", "राम्रो").inOrder()
        assertThat(entries[0].romanAliases).containsExactly("namaskar", "namaste").inOrder()
    }

    @Test fun duplicateWordsKeepHighestFrequency() {
        val merged = Lexicons.latin(listOf(LexiconEntry("Hi", 5), LexiconEntry("hi", 50)))
        assertThat(merged.size).isEqualTo(1)
        assertThat(merged.frequency("hi")).isEqualTo(50)
    }
}
