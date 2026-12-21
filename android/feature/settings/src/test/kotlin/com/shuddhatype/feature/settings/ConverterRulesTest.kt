package com.shuddhatype.feature.settings

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/** What the Preeti page decides before and after it calls the engine. */
class ConverterRulesTest {
    private val toUnicode = ConvertDirection.TO_UNICODE
    private val toPreeti = ConvertDirection.TO_PREETI

    @Test
    fun `nothing but blank space is nothing to convert`() {
        for (way in ConvertDirection.entries) {
            assertThat(ConverterRules.check(way, "")).isEqualTo(ConvertProblem.EMPTY)
            assertThat(ConverterRules.check(way, "  \n\t ")).isEqualTo(ConvertProblem.EMPTY)
        }
    }

    @Test
    fun `text of the right kind passes in each direction`() {
        assertThat(ConverterRules.check(toUnicode, "g]kfn")).isNull()
        assertThat(ConverterRules.check(toUnicode, "d]/f] gfd /fd xf] .")).isNull()
        assertThat(ConverterRules.check(toPreeti, "नेपाल")).isNull()
        assertThat(ConverterRules.check(toPreeti, "मेरो नाम राम हो।")).isNull()
        // Unicode with an English word in it is still Unicode.
        assertThat(ConverterRules.check(toPreeti, "नेपाल Telecom को सूचना")).isNull()
    }

    @Test
    fun `Unicode text is not converted to Unicode again`() {
        assertThat(ConverterRules.check(toUnicode, "नेपाल")).isEqualTo(ConvertProblem.ALREADY_UNICODE)
        assertThat(ConverterRules.check(toUnicode, "मिति: २०८३/०९/०६")).isEqualTo(ConvertProblem.ALREADY_UNICODE)
    }

    @Test
    fun `text the Preeti font draws nothing of is not Preeti`() {
        assertThat(ConverterRules.check(toUnicode, "漢字")).isEqualTo(ConvertProblem.NOT_PREETI)
        assertThat(ConverterRules.check(toUnicode, "😀")).isEqualTo(ConvertProblem.NOT_PREETI)
    }

    @Test
    fun `text without Devanagari has nothing to turn into Preeti`() {
        assertThat(ConverterRules.check(toPreeti, "g]kfn")).isEqualTo(ConvertProblem.NO_DEVANAGARI)
        assertThat(ConverterRules.check(toPreeti, "Hello 123")).isEqualTo(ConvertProblem.NO_DEVANAGARI)
    }

    @Test
    fun `one go takes the limit and not one character more`() {
        val full = "g]kfn ".repeat(ConverterRules.MAX_INPUT / 6)
        assertThat(full.length).isEqualTo(ConverterRules.MAX_INPUT)
        assertThat(ConverterRules.check(toUnicode, full)).isNull()
        assertThat(ConverterRules.check(toUnicode, full + "g")).isEqualTo(ConvertProblem.TOO_LONG)
        assertThat(ConverterRules.check(toPreeti, "क".repeat(ConverterRules.MAX_INPUT + 1))).isEqualTo(ConvertProblem.TOO_LONG)
    }

    @Test
    fun `converts both ways`() {
        assertThat(ConverterRules.convert(toUnicode, "g]kfn")).isEqualTo(Conversion("नेपाल"))
        assertThat(ConverterRules.convert(toPreeti, "नेपाल")).isEqualTo(Conversion("g]kfn"))
        val sentence = "मेरो नाम राम हो।"
        val keys = ConverterRules.convert(toPreeti, sentence).text
        assertThat(keys.none { it in '\u0900'..'\u097F' }).isTrue()
        assertThat(ConverterRules.convert(toUnicode, keys).text).isEqualTo(sentence)
    }

    @Test
    fun `line breaks and paragraphs come through as they went in`() {
        val notice = "सूचना\n\nमिति २०८३ साल पुस ६ गते\nसबैमा जानकारी गराइन्छ।\n"
        val keys = ConverterRules.convert(toPreeti, notice).text
        assertThat(keys.count { it == '\n' }).isEqualTo(notice.count { it == '\n' })
        assertThat(ConverterRules.convert(toUnicode, keys).text).isEqualTo(notice)
    }

    @Test
    fun `signs the font lacks are reported only on the way to Preeti`() {
        val priced = ConverterRules.convert(toPreeti, "मूल्य # १०० * २ & कर")
        assertThat(priced.lacking).isEqualTo("#*&")
        assertThat(ConverterRules.convert(toPreeti, "नेपाल").lacking).isEmpty()
        assertThat(ConverterRules.convert(toUnicode, "g]kfn").lacking).isEmpty()
        assertThat(ConverterRules.spaced("#*&")).isEqualTo("# * &")
        assertThat(ConverterRules.spaced("")).isEmpty()
    }

    @Test
    fun `pasted text that can only be one kind chooses the direction`() {
        for (current in ConvertDirection.entries) {
            assertWithMessage("Preeti, from $current").that(ConverterRules.directionFor("g]kfn", current)).isEqualTo(toUnicode)
            assertWithMessage("Unicode, from $current").that(ConverterRules.directionFor("नेपाल", current)).isEqualTo(toPreeti)
            // Figures and punctuation beside Devanagari are still plainly Unicode.
            assertWithMessage("dated, from $current")
                .that(ConverterRules.directionFor("मिति: 2083/09/06 (आइतबार)", current)).isEqualTo(toPreeti)
        }
    }

    @Test
    fun `pasted text that could be either keeps the direction already chosen`() {
        for (current in ConvertDirection.entries) {
            // Unicode with an English word, or Preeti converted in part: nobody can tell.
            assertThat(ConverterRules.directionFor("नेपाल Telecom को सूचना", current)).isEqualTo(current)
            assertThat(ConverterRules.directionFor("नेपाल g]kfn", current)).isEqualTo(current)
            // Nothing either font draws.
            assertThat(ConverterRules.directionFor("漢字", current)).isEqualTo(current)
            assertThat(ConverterRules.directionFor("   ", current)).isEqualTo(current)
        }
    }

    @Test
    fun `whatever passes the check is converted without a fault`() {
        val samples = listOf(
            "g]kfn", "नेपाल", "नेपाल Telecom को सूचना", "नेपाल g]kfn", "{{{{", "mmmm", "्््", "ि", "\u200D\u200C",
            "a@b.com", "https://example.com/?q=1", "१२३ 456 !@#", "क्ष त्र ज्ञ श्र", "\r\n\r\n", "😀 नमस्ते 😀",
        )
        for (sample in samples) {
            for (way in ConvertDirection.entries) {
                if (ConverterRules.check(way, sample) == null) {
                    assertWithMessage("$way: $sample").that(ConverterRules.convert(way, sample).text).isNotEmpty()
                }
            }
        }
    }
}
