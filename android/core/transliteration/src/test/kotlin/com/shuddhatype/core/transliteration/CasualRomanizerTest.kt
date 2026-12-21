package com.shuddhatype.core.transliteration

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CasualRomanizerTest {
    @Test fun romanizesLikeChat() {
        assertThat(CasualRomanizer.romanize("राम्रो")).isEqualTo("ramro")
        assertThat(CasualRomanizer.romanize("नमस्ते")).isEqualTo("namaste")
        assertThat(CasualRomanizer.romanize("हुन्छ")).isEqualTo("huncha")
        assertThat(CasualRomanizer.romanize("छ")).isEqualTo("cha")
        assertThat(CasualRomanizer.romanize("घर")).isEqualTo("ghar")
        assertThat(CasualRomanizer.romanize("गर्छु")).isEqualTo("garchu")
        assertThat(CasualRomanizer.romanize("ज्ञान")).isEqualTo("gyan")
    }
}
