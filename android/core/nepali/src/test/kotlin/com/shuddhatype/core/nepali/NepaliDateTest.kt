package com.shuddhatype.core.nepali

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

class NepaliDateTest {

    private fun bs(date: LocalDate): BsDate? = NepaliDate.fromGregorian(date.year, date.monthValue, date.dayOfMonth)

    @Test
    fun `the table starts on Baisakh 1 of 1975, a Saturday`() {
        assertThat(NepaliDate.fromGregorian(1918, 4, 13)).isEqualTo(BsDate(1975, 1, 1, 6))
        assertThat(NepaliDate.fromGregorian(1918, 4, 12)).isNull()
    }

    @Test
    fun `published New Year dates`() {
        // Baisakh 1 as it was celebrated, year by year.
        val newYears = mapOf(
            2070 to LocalDate.of(2013, 4, 14),
            2071 to LocalDate.of(2014, 4, 14),
            2072 to LocalDate.of(2015, 4, 14),
            2073 to LocalDate.of(2016, 4, 13),
            2074 to LocalDate.of(2017, 4, 14),
            2075 to LocalDate.of(2018, 4, 14),
            2076 to LocalDate.of(2019, 4, 14),
            2077 to LocalDate.of(2020, 4, 13),
            2078 to LocalDate.of(2021, 4, 14),
            2079 to LocalDate.of(2022, 4, 14),
            2080 to LocalDate.of(2023, 4, 14),
            2081 to LocalDate.of(2024, 4, 13),
            2082 to LocalDate.of(2025, 4, 14),
            2083 to LocalDate.of(2026, 4, 14),
        )
        newYears.forEach { (year, date) ->
            val converted = bs(date)!!
            assertThat(Triple(converted.year, converted.month, converted.day)).isEqualTo(Triple(year, 1, 1))
            // The day before still belongs to the old year.
            assertThat(bs(date.minusDays(1))!!.year).isEqualTo(year - 1)
        }
    }

    @Test
    fun `21 December 2026 is Pus 6 of 2083, a Monday`() {
        val date = NepaliDate.fromGregorian(2026, 12, 21)

        assertThat(date).isEqualTo(BsDate(2083, 9, 6, 1))
        assertThat(NepaliDate.formats(date!!)).containsExactly(
            "२०८३/०९/०६",
            "२०८३ पुस ६",
            "२०८३ साल पुस ६ गते",
            "पुस ६, २०८३ सोमबार",
        ).inOrder()
    }

    @Test
    fun `the weekday is the real one`() {
        var day = LocalDate.of(2024, 1, 1)
        repeat(800) {
            // java.time: Monday = 1 … Sunday = 7. Here: Sunday = 0.
            assertThat(bs(day)!!.weekday).isEqualTo(day.dayOfWeek.value % 7)
            day = day.plusDays(1)
        }
    }

    @Test
    fun `every day of the table follows the one before`() {
        var day = LocalDate.of(1918, 4, 13)
        var previous = bs(day)!!
        var count = 1
        while (true) {
            day = day.plusDays(1)
            val next = bs(day) ?: break
            val lengths = NepaliDate.monthLengths(previous.year)!!
            val expected = when {
                previous.day < lengths[previous.month - 1] -> Triple(previous.year, previous.month, previous.day + 1)
                previous.month < 12 -> Triple(previous.year, previous.month + 1, 1)
                else -> Triple(previous.year + 1, 1, 1)
            }
            assertThat(Triple(next.year, next.month, next.day)).isEqualTo(expected)
            previous = next
            count++
        }
        // The last day of the table is the last day of Chait 2099.
        assertThat(previous.year).isEqualTo(NepaliDate.LAST_YEAR)
        assertThat(previous.month).isEqualTo(12)
        assertThat(previous.day).isEqualTo(NepaliDate.monthLengths(NepaliDate.LAST_YEAR)!![11])
        assertThat(count).isEqualTo((NepaliDate.FIRST_YEAR..NepaliDate.LAST_YEAR).sumOf { NepaliDate.monthLengths(it)!!.sum() })
    }

    @Test
    fun `a year has 365 or 366 days and months of 29 to 32`() {
        for (year in NepaliDate.FIRST_YEAR..NepaliDate.LAST_YEAR) {
            val lengths = NepaliDate.monthLengths(year)!!
            assertThat(lengths).hasSize(12)
            assertThat(lengths.sum()).isIn(listOf(365, 366))
            assertThat(lengths.all { it in 29..32 }).isTrue()
        }
        assertThat(NepaliDate.monthLengths(1974)).isNull()
        assertThat(NepaliDate.monthLengths(2100)).isNull()
    }

    @Test
    fun `the table follows the sun over 125 years`() {
        // 125 BS years must be as long as 125 solar years, give or take a day or two.
        val days = (NepaliDate.FIRST_YEAR..NepaliDate.LAST_YEAR).sumOf { NepaliDate.monthLengths(it)!!.sum() }
        assertThat(days.toDouble() / 125).isWithin(0.02).of(365.2564)
    }

    @Test
    fun `names of months and days`() {
        assertThat((1..12).map(NepaliDate::monthName)).containsExactly(
            "बैशाख", "जेठ", "असार", "साउन", "भदौ", "असोज", "कात्तिक", "मंसिर", "पुस", "माघ", "फागुन", "चैत",
        ).inOrder()
        assertThat((0..6).map(NepaliDate::weekdayName)).containsExactly(
            "आइतबार", "सोमबार", "मंगलबार", "बुधबार", "बिहीबार", "शुक्रबार", "शनिबार",
        ).inOrder()
        assertThat(NepaliDate.digits(6, 2)).isEqualTo("०६")
        assertThat(NepaliDate.digits(2083)).isEqualTo("२०८३")
    }
}
