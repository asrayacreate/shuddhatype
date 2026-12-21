package com.shuddhatype.core.transliteration

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PhoneticKeyTest {

    private fun assertSameKey(roman: String, devanagari: String) {
        assertThat(PhoneticKey.fromRoman(roman)).isEqualTo(PhoneticKey.fromDevanagari(devanagari))
    }

    @Test fun commonChatSpellingsMatchDictionaryWords() {
        assertSameKey("namaste", "नमस्ते")
        assertSameKey("ramro", "राम्रो")
        assertSameKey("dhanyabad", "धन्यवाद")
        assertSameKey("dhanyawad", "धन्यवाद")
        assertSameKey("cha", "छ")
        assertSameKey("xa", "छ")
        assertSameKey("chha", "छ")
        assertSameKey("hunuhuncha", "हुनुहुन्छ")
        assertSameKey("garchu", "गर्छु")
        assertSameKey("tapai", "तपाईं")
        assertSameKey("timilai", "तिमीलाई")
        assertSameKey("sathi", "साथी")
        assertSameKey("khana", "खाना")
        assertSameKey("maya", "माया")
        assertSameKey("gyan", "ज्ञान")
        assertSameKey("sansar", "संसार")
        assertSameKey("kripa", "कृपा")
        assertSameKey("shree", "श्री")
    }

    @Test fun differentWordsKeepDifferentKeys() {
        assertThat(PhoneticKey.fromDevanagari("खाना")).isNotEqualTo(PhoneticKey.fromDevanagari("काना"))
        assertThat(PhoneticKey.fromRoman("ghar")).isNotEqualTo(PhoneticKey.fromRoman("gar"))
    }

    @Test fun keyNeverEmptyForSingleVowelWord() {
        assertThat(PhoneticKey.fromRoman("a")).isEqualTo("a")
        assertThat(PhoneticKey.fromDevanagari("अ")).isEqualTo("a")
    }
}
