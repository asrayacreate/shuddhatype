package com.shuddhatype.core.nepali

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AmountsTest {

    @Test
    fun `a figure is offered five ways, Nepali first`() {
        val choices = Amounts.choices("123456")

        assertThat(choices.map { it.form }).containsExactlyElementsIn(AmountForm.entries).inOrder()
        assertThat(choices.map { it.text }).containsExactly(
            "एक लाख तेइस हजार चार सय छपन्न",
            "एक लाख तेइस हजार चार सय छपन्न रुपैयाँ मात्र",
            "१,२३,४५६",
            "One Lakh Twenty Three Thousand Four Hundred Fifty Six",
            "Rupees One Lakh Twenty Three Thousand Four Hundred Fifty Six Only",
        ).inOrder()
    }

    @Test
    fun `two to nine digits are an amount`() {
        assertThat(Amounts.choices("5")).isEmpty()
        assertThat(Amounts.choices("50")).hasSize(5)
        assertThat(Amounts.choices("999999999")).hasSize(5)
        assertThat(Amounts.choices("1234567890")).isEmpty()
    }

    @Test
    fun `phone, account and padded numbers get nothing`() {
        assertThat(Amounts.choices("9841234567")).isEmpty()
        assertThat(Amounts.choices("0123")).isEmpty()
        assertThat(Amounts.choices("")).isEmpty()
        assertThat(Amounts.choices("12a")).isEmpty()
    }

    @Test
    fun `digits typed in groups or in Devanagari are one figure`() {
        assertThat(Amounts.digitsOf("5 45 000")).isEqualTo("545000")
        assertThat(Amounts.digitsOf("१२३")).isEqualTo("123")
        assertThat(Amounts.digitsOf("५ 45 ०००")).isEqualTo("545000")
        assertThat(Amounts.digitsOf("500 ")).isEqualTo("500")
        assertThat(Amounts.digitsOf("")).isEmpty()
        assertThat(Amounts.digitsOf("12a")).isNull()
        assertThat(Amounts.digitsOf("1,200")).isNull()
    }
}
