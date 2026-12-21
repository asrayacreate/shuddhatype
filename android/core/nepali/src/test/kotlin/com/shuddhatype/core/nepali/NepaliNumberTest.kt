package com.shuddhatype.core.nepali

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NepaliNumberTest {

    @Test
    fun `an amount is spelled out with lakh, thousand and hundred`() {
        assertThat(NepaliNumber.toWords("123456")).isEqualTo("एक लाख तेइस हजार चार सय छपन्न")
        assertThat(NepaliNumber.toWords("545000")).isEqualTo("पाँच लाख पैँतालिस हजार")
        assertThat(NepaliNumber.toWords("75")).isEqualTo("पचहत्तर")
    }

    @Test
    fun `round numbers have no trailing words`() {
        assertThat(NepaliNumber.toWords("100")).isEqualTo("एक सय")
        assertThat(NepaliNumber.toWords("1000")).isEqualTo("एक हजार")
        assertThat(NepaliNumber.toWords("100000")).isEqualTo("एक लाख")
        assertThat(NepaliNumber.toWords("10000000")).isEqualTo("एक करोड")
        assertThat(NepaliNumber.toWords("101")).isEqualTo("एक सय एक")
        assertThat(NepaliNumber.toWords("10000001")).isEqualTo("एक करोड एक")
    }

    @Test
    fun `zero and the largest amount`() {
        assertThat(NepaliNumber.toWords("0")).isEqualTo("शून्य")
        assertThat(NepaliNumber.toWords("999999999"))
            .isEqualTo("उनान्सय करोड उनान्सय लाख उनान्सय हजार नौ सय उनान्सय")
    }

    @Test
    fun `every number below a hundred has its own word`() {
        val words = (0..99).map { NepaliNumber.toWords(it.toString()) }
        assertThat(words).doesNotContain(null)
        assertThat(words.toSet()).hasSize(100)
        assertThat(words.none { it.isNullOrBlank() || ' ' in it }).isTrue()
    }

    @Test
    fun `what is not an amount is not spelled out`() {
        assertThat(NepaliNumber.toWords("")).isNull()
        assertThat(NepaliNumber.toWords("0123")).isNull()
        assertThat(NepaliNumber.toWords("9841234567")).isNull()
        assertThat(NepaliNumber.toWords("12a")).isNull()
        assertThat(NepaliNumber.toWords("१२३")).isNull()
        assertThat(NepaliNumber.format("")).isNull()
        assertThat(NepaliNumber.format("007")).isNull()
        assertThat(NepaliNumber.format("9841234567")).isNull()
    }

    @Test
    fun `commas fall after three digits and then after every two`() {
        assertThat(NepaliNumber.format("5")).isEqualTo("५")
        assertThat(NepaliNumber.format("50")).isEqualTo("५०")
        assertThat(NepaliNumber.format("500")).isEqualTo("५००")
        assertThat(NepaliNumber.format("5000")).isEqualTo("५,०००")
        assertThat(NepaliNumber.format("50000")).isEqualTo("५०,०००")
        assertThat(NepaliNumber.format("123456")).isEqualTo("१,२३,४५६")
        assertThat(NepaliNumber.format("5000000")).isEqualTo("५०,००,०००")
        assertThat(NepaliNumber.format("999999999")).isEqualTo("९९,९९,९९,९९९")
    }

    @Test
    fun `digits of both scripts are understood`() {
        assertThat(NepaliNumber.toNepaliDigits("2083/09/06")).isEqualTo("२०८३/०९/०६")
        assertThat(NepaliNumber.latinDigit('७')).isEqualTo('7')
        assertThat(NepaliNumber.latinDigit('0')).isEqualTo('0')
        assertThat(NepaliNumber.latinDigit('९')).isEqualTo('9')
        assertThat(NepaliNumber.latinDigit('क')).isNull()
        assertThat(NepaliNumber.latinDigit(' ')).isNull()
    }
}
