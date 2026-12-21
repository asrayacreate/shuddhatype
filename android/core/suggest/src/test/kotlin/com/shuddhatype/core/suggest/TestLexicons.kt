package com.shuddhatype.core.suggest

import com.shuddhatype.core.common.InputLanguage

internal object TestLexicons {
    val nepali: Lexicon = Lexicons.nepali(
        listOf(
            LexiconEntry("नमस्ते", 5_000),
            LexiconEntry("राम्रो", 8_000),
            LexiconEntry("राम", 2_000),
            LexiconEntry("रम", 300),
            LexiconEntry("धन्यवाद", 6_000),
            LexiconEntry("छ", 50_000),
            LexiconEntry("छन्", 20_000),
            LexiconEntry("हुनुहुन्छ", 7_000),
            LexiconEntry("कस्तो", 9_000),
            LexiconEntry("तपाईं", 12_000),
            LexiconEntry("माया", 4_000),
            LexiconEntry("खाना", 5_000),
            LexiconEntry("नेपाल", 10_000),
            LexiconEntry("काठमाडौं", 3_000, listOf("kathmandu", "ktm")),
        ),
    )

    val english: Lexicon = Lexicons.latin(
        listOf(
            LexiconEntry("the", 10_000),
            LexiconEntry("then", 5_000),
            LexiconEntry("hello", 3_000),
            LexiconEntry("help", 2_500),
            LexiconEntry("world", 2_000),
            LexiconEntry("word", 2_200),
        ),
    )

    val provider = LexiconProvider { language ->
        when (language) {
            InputLanguage.ENGLISH -> english
            else -> nepali
        }
    }
}
