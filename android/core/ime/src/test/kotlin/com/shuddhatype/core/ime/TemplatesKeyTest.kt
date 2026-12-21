package com.shuddhatype.core.ime

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.ime.input.StripMode
import com.shuddhatype.core.ime.layout.KeyAction
import com.shuddhatype.core.nepali.LetterTemplate
import com.shuddhatype.core.nepali.LetterTemplates
import org.junit.Test

/** The ढाँचा key offers the letters by name and types the picked one whole. */
class TemplatesKeyTest {

    private fun Rig.lettersKey(): Rig = apply { controller.onKey(KeyAction.Templates) }

    @Test
    fun `the key offers the five letters by name and types nothing`() {
        val rig = Rig().start().lettersKey()

        assertThat(rig.state.strip.mode).isEqualTo(StripMode.CHOICES)
        assertThat(rig.choices).containsExactly(
            "निवेदन", "सिफारिस माग", "व्यावसायिक पत्र", "कोटेशन पठाउने पत्र", "बिदाको निवेदन",
        ).inOrder()
        assertThat(rig.text).isEmpty()
    }

    @Test
    fun `picking a letter writes the whole of it into the field`() {
        val rig = Rig().start().lettersKey().pickChoice("बिदाको निवेदन")

        val letter = LetterTemplates.BUILT_IN.single { it.name == "बिदाको निवेदन" }
        assertThat(rig.text).isEqualTo(letter.body)
        assertThat(rig.text.lines().first()).isEqualTo("श्रीमान् [पद] ज्यू,")
        assertThat(rig.text).contains("विषय: बिदा पाउँ भन्ने सम्बन्धमा।")
        assertThat(rig.choices).isEmpty()
        assertThat(rig.editor.composingText).isEmpty()
    }

    @Test
    fun `the user's own letters come first`() {
        val rig = Rig()
        rig.letters = LetterTemplates.merged(listOf(LetterTemplate("काम सम्पन्न पत्र", "श्रीमान् [नाम] ज्यू,\nकाम सकियो।")))
        rig.start().lettersKey()

        assertThat(rig.choices.first()).isEqualTo("काम सम्पन्न पत्र")
        assertThat(rig.choices).hasSize(6)

        rig.pickChoice("काम सम्पन्न पत्र")
        assertThat(rig.text).isEqualTo("श्रीमान् [नाम] ज्यू,\nकाम सकियो।")
    }

    @Test
    fun `the letter goes where the cursor is, after the word being typed`() {
        val rig = Rig().start().type("ghar").lettersKey()
        assertThat(rig.text).isEqualTo("घर")

        rig.letters = listOf(LetterTemplate("छोटो", "[नाम] ज्यू"))
        rig.lettersKey().pickChoice("छोटो")
        assertThat(rig.text).isEqualTo("घर[नाम] ज्यू")
    }

    @Test
    fun `typing goes on normally after a letter`() {
        val rig = Rig()
        rig.letters = listOf(LetterTemplate("छोटो", "नमस्कार,"))
        rig.start().lettersKey().pickChoice("छोटो").type(" ghar ")

        assertThat(rig.text).isEqualTo("नमस्कार, घर ")
    }

    @Test
    fun `a letter is not learned as words`() {
        val rig = Rig().start().lettersKey().pickChoice("निवेदन").type(" ghar ramro ")

        assertThat(rig.learnedWords).containsExactly("घर")
    }

    @Test
    fun `the same letters are offered in every mode`() {
        InputLanguage.entries.forEach { language ->
            assertThat(Rig().start(language = language).lettersKey().choices).hasSize(5)
        }
    }

    @Test
    fun `typing something else takes the names away`() {
        assertThat(Rig().start().lettersKey().type("g").choices).isEmpty()
        assertThat(Rig().start().lettersKey().backspace().choices).isEmpty()
        assertThat(Rig().start().lettersKey().enter().choices).isEmpty()
        // The date key takes over the strip.
        val rig = Rig().start().lettersKey()
        rig.controller.onKey(KeyAction.Date)
        assertThat(rig.choices.first()).isEqualTo("२०८३/०९/०६")
    }

    @Test
    fun `with no letters at all the key shows nothing`() {
        val rig = Rig()
        rig.letters = emptyList()
        rig.start().lettersKey()

        assertThat(rig.choices).isEmpty()
        assertThat(rig.state.strip.mode).isNotEqualTo(StripMode.CHOICES)
    }

    @Test
    fun `the key does nothing in a password, number or address field`() {
        (Fields.SECRET + Fields.NUMERIC + Fields.ADDRESS + Fields.RAW_KEYS).forEach { field ->
            val rig = Rig().start(field).lettersKey()

            assertThat(rig.choices).isEmpty()
            assertThat(rig.state.strip.mode).isNotEqualTo(StripMode.CHOICES)
            assertThat(rig.text).isEmpty()
        }
    }
}
