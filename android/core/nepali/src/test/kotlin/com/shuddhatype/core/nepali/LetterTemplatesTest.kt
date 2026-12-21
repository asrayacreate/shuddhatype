package com.shuddhatype.core.nepali

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LetterTemplatesTest {

    @Test
    fun `the five letters of the old app are there, in order`() {
        assertThat(LetterTemplates.BUILT_IN.map { it.name }).containsExactly(
            "निवेदन",
            "सिफारिस माग",
            "व्यावसायिक पत्र",
            "कोटेशन पठाउने पत्र",
            "बिदाको निवेदन",
        ).inOrder()
    }

    @Test
    fun `every letter has a date, a subject, a greeting, a closing and blanks to fill`() {
        LetterTemplates.BUILT_IN.forEach { letter ->
            assertThat(letter.body).contains("मिति: [मिति]")
            assertThat(letter.body).contains("विषय: ")
            assertThat(letter.body).contains("महोदय,")
            assertThat(letter.body).contains("भवदीय,")
            assertThat(LetterTemplates.blanks(letter.body).size).isAtLeast(5)
            assertThat(LetterTemplates.check(letter.name, letter.body)).isNull()
            // Nothing is left half-open, and no line ends in a stray space.
            assertThat(letter.body.count { it == '[' }).isEqualTo(letter.body.count { it == ']' })
            assertThat(letter.body.lines().none { it != it.trimEnd() }).isTrue()
            assertThat(letter.body).isEqualTo(letter.body.trim())
        }
    }

    @Test
    fun `the application letter reads as it did in the old app`() {
        val body = LetterTemplates.BUILT_IN.first().body

        assertThat(body.lines().first()).isEqualTo("श्रीमान् [पद] ज्यू,")
        assertThat(body).contains("तसर्थ, माथि उल्लेख भएबमोजिम [माग] गरिदिनुहुन यो निवेदन पेस गरेको छु।")
        assertThat(body.lines().last()).isEqualTo("[इमेल]")
        assertThat(body.lines()).hasSize(22)
    }

    @Test
    fun `blanks are found in order, the empty one too`() {
        assertThat(LetterTemplates.blanks("श्रीमान् [पद] ज्यू, [ ] र [मिति]")).containsExactly("[पद]", "[ ]", "[मिति]").inOrder()
        assertThat(LetterTemplates.blanks("कुनै खाली ठाउँ छैन")).isEmpty()
        assertThat(LetterTemplates.blanks("[खुला\nबन्द]")).isEmpty()
    }

    @Test
    fun `a letter of one's own needs a readable name and some text`() {
        assertThat(LetterTemplates.check("काम सम्पन्न पत्र", "श्रीमान् [नाम] ज्यू")).isNull()
        assertThat(LetterTemplates.check("क", "पाठ")).isEqualTo(TemplateProblem.NAME_TOO_SHORT)
        assertThat(LetterTemplates.check("", "पाठ")).isEqualTo(TemplateProblem.NAME_TOO_SHORT)
        assertThat(LetterTemplates.check("क".repeat(41), "पाठ")).isEqualTo(TemplateProblem.NAME_TOO_LONG)
        assertThat(LetterTemplates.check("दुई\nहरफ", "पाठ")).isEqualTo(TemplateProblem.NAME_HAS_LINE_BREAK)
        assertThat(LetterTemplates.check("नाम", "")).isEqualTo(TemplateProblem.BODY_EMPTY)
        assertThat(LetterTemplates.check("नाम", "  \n ")).isEqualTo(TemplateProblem.BODY_EMPTY)
        assertThat(LetterTemplates.check("नाम", "क".repeat(4000))).isNull()
        assertThat(LetterTemplates.check("नाम", "क".repeat(4001))).isEqualTo(TemplateProblem.BODY_TOO_LONG)
    }

    @Test
    fun `one's own letters come first and replace a built-in one of the same name`() {
        val own = listOf(LetterTemplate("भुक्तानी ताकेता", "…"), LetterTemplate("निवेदन", "मेरो आफ्नै निवेदन"))

        val all = LetterTemplates.merged(own)

        assertThat(all.map { it.name }).containsExactly(
            "भुक्तानी ताकेता", "निवेदन", "सिफारिस माग", "व्यावसायिक पत्र", "कोटेशन पठाउने पत्र", "बिदाको निवेदन",
        ).inOrder()
        assertThat(all.first { it.name == "निवेदन" }.body).isEqualTo("मेरो आफ्नै निवेदन")
        assertThat(LetterTemplates.merged(emptyList())).isEqualTo(LetterTemplates.BUILT_IN)
    }
}
