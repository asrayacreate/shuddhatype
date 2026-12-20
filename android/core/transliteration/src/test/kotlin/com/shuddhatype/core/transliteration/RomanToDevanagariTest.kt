package com.shuddhatype.core.transliteration

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RomanToDevanagariTest {
    private val engine = RomanToDevanagari()

    private fun assertConverts(roman: String, expected: String) {
        assertThat(engine.transliterate(roman)).isEqualTo(expected)
    }

    @Test fun simpleWords() {
        assertConverts("namaste", "नमस्ते")
        assertConverts("kasto", "कस्तो")
        assertConverts("ghar", "घर")
        assertConverts("kamal", "कमल")
    }

    @Test fun longVowelsAndMatras() {
        assertConverts("raamro", "राम्रो")
        assertConverts("tapaaii", "तपाई")
        assertConverts("saathii", "साथी")
        assertConverts("pustak", "पुस्तक")
        assertConverts("kRpaa", "कृपा")
    }

    @Test fun aspiratesAndConjuncts() {
        assertConverts("garchhu", "गर्छु")
        assertConverts("dhanyavaad", "धन्यवाद")
        assertConverts("kshetra", "क्षेत्र")
        assertConverts("shree", "श्री")
    }

    @Test fun chatSpellings() {
        assertConverts("xa", "छ")
        assertConverts("garxu", "गर्छु")
    }

    @Test fun retroflexCapitals() {
        assertConverts("Thik", "ठिक")
        assertConverts("aDDaa", "अड्डा")
        assertConverts("baaN", "बाण")
    }

    @Test fun capitalWithoutOwnRuleActsLowercase() {
        assertConverts("Kathmandu", "कथ्मन्दु")
        // A capitalised word start reads as lower case: "Aamaa" -> आमा, not आअमा.
        assertConverts("Aamaa", "आमा")
        assertConverts("Ramro", "रम्रो")
    }

    @Test fun signsAndVirama() {
        assertConverts("haaMsa", "हांस")
        assertConverts("chhan_", "छन्")
        assertConverts("du:kha", "दु:ख")
    }

    @Test fun punctuationAndDigits() {
        assertConverts("ma thik chhu.", "म थिक छु।")
        val withDigits = RomanToDevanagari(TransliterationOptions(devanagariDigits = true))
        assertThat(withDigits.transliterate("2083 saal")).isEqualTo("२०८३ साल")
    }

    @Test fun independentVowelsAfterVowels() {
        assertConverts("aaja", "आज")
        assertConverts("gaau", "गाउ")
        assertConverts("aai", "आइ")
    }
}
