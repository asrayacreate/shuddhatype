package com.shuddhatype.core.nepali

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class EnglishNumberTest {

    @Test
    fun `an amount is spelled out with lakh and crore, not million`() {
        assertThat(EnglishNumber.toWords("123")).isEqualTo("One Hundred Twenty Three")
        assertThat(EnglishNumber.toWords("545000")).isEqualTo("Five Lakh Forty Five Thousand")
        assertThat(EnglishNumber.toWords("123456")).isEqualTo("One Lakh Twenty Three Thousand Four Hundred Fifty Six")
        assertThat(EnglishNumber.toWords("10000000")).isEqualTo("One Crore")
        assertThat(EnglishNumber.toWords("999999999"))
            .isEqualTo("Ninety Nine Crore Ninety Nine Lakh Ninety Nine Thousand Nine Hundred Ninety Nine")
    }

    @Test
    fun `teens, tens and hundreds`() {
        assertThat(EnglishNumber.toWords("0")).isEqualTo("Zero")
        assertThat(EnglishNumber.toWords("7")).isEqualTo("Seven")
        assertThat(EnglishNumber.toWords("19")).isEqualTo("Nineteen")
        assertThat(EnglishNumber.toWords("20")).isEqualTo("Twenty")
        assertThat(EnglishNumber.toWords("110")).isEqualTo("One Hundred Ten")
        assertThat(EnglishNumber.toWords("900")).isEqualTo("Nine Hundred")
        assertThat(EnglishNumber.toWords("1001")).isEqualTo("One Thousand One")
    }

    @Test
    fun `what is not an amount is not spelled out`() {
        assertThat(EnglishNumber.toWords("")).isNull()
        assertThat(EnglishNumber.toWords("0123")).isNull()
        assertThat(EnglishNumber.toWords("9841234567")).isNull()
        assertThat(EnglishNumber.toWords("12a")).isNull()
    }
}
