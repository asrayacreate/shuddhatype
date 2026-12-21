package com.shuddhatype.core.ime

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.TypingSettings
import com.shuddhatype.core.ime.input.StripMode
import com.shuddhatype.core.ime.layout.KeyAction
import com.shuddhatype.core.ime.layout.Layer
import org.junit.Test
import java.time.LocalDate

/** The मिति key offers today's Bikram Sambat date four ways and types the one that is picked. */
class DateKeyTest {

    private fun Rig.dateKey(): Rig = apply { controller.onKey(KeyAction.Date) }

    @Test
    fun `the key offers today's date in four forms and types nothing`() {
        val rig = Rig().start().dateKey()

        assertThat(rig.state.strip.mode).isEqualTo(StripMode.CHOICES)
        assertThat(rig.choices).containsExactly(
            "२०८३/०९/०६",
            "२०८३ पुस ६",
            "२०८३ साल पुस ६ गते",
            "पुस ६, २०८३ सोमबार",
        ).inOrder()
        assertThat(rig.text).isEmpty()
    }

    @Test
    fun `the picked form is typed with a space after it`() {
        val rig = Rig().start().type("miti ").dateKey().pickChoice("२०८३ साल पुस ६ गते")

        assertThat(rig.text).isEqualTo("मिति २०८३ साल पुस ६ गते ")
        assertThat(rig.choices).isEmpty()
    }

    @Test
    fun `no space is put in front of the date`() {
        val rig = Rig().start().key("(").dateKey().pickChoice("२०८३/०९/०६")

        assertThat(rig.text).isEqualTo("(२०८३/०९/०६ ")
    }

    @Test
    fun `the word being typed is finished first`() {
        val rig = Rig().start().type("ghar").dateKey()

        assertThat(rig.text).isEqualTo("घर")
        assertThat(rig.editor.composingText).isEmpty()
        rig.pickChoice("२०८३ पुस ६")
        assertThat(rig.text).isEqualTo("घर२०८३ पुस ६ ")
    }

    @Test
    fun `it follows the calendar`() {
        val rig = Rig().start()
        rig.today = LocalDate.of(2026, 4, 14)
        assertThat(rig.dateKey().choices.first()).isEqualTo("२०८३/०१/०१")

        rig.today = LocalDate.of(2026, 4, 13)
        assertThat(rig.dateKey().choices).contains("चैत ३०, २०८२ सोमबार")
    }

    @Test
    fun `the same date is offered in every mode`() {
        InputLanguage.entries.forEach { language ->
            assertThat(Rig().start(language = language).dateKey().choices.first()).isEqualTo("२०८३/०९/०६")
        }
    }

    @Test
    fun `typing something else takes the dates away`() {
        assertThat(Rig().start().dateKey().type("g").choices).isEmpty()
        assertThat(Rig().start().dateKey().key(",").choices).isEmpty()
        assertThat(Rig().start().dateKey().backspace().choices).isEmpty()
        assertThat(Rig().start().dateKey().enter().choices).isEmpty()
    }

    @Test
    fun `a figure typed before the key is left alone`() {
        val rig = Rig().start().type("500").dateKey().pickChoice("२०८३ पुस ६")

        // The date is not an amount: the digits stay and nothing is put between them.
        assertThat(rig.text).isEqualTo("500२०८३ पुस ६ ")
    }

    @Test
    fun `the date is not learned as a word`() {
        // A word is learned once the next one is begun; the date itself never is.
        val rig = Rig().start().dateKey().pickChoice("२०८३ पुस ६").type("ghar ramro ")

        assertThat(rig.text).isEqualTo("२०८३ पुस ६ घर राम्रो ")
        assertThat(rig.learnedWords).containsExactly("घर")
    }

    @Test
    fun `a clock outside the calendar table offers nothing`() {
        val rig = Rig().start()
        rig.today = LocalDate.of(1900, 1, 1)
        assertThat(rig.dateKey().choices).isEmpty()

        rig.today = LocalDate.of(2050, 1, 1)
        assertThat(rig.dateKey().choices).isEmpty()
    }

    @Test
    fun `the key is shown in ordinary text only`() {
        fun shown(rig: Rig): Boolean {
            rig.controller.onKey(KeyAction.ShowLayer(Layer.SYMBOLS))
            return rig.state.layout.documentKeys
        }
        assertThat(shown(Rig().start())).isTrue()
        assertThat(shown(Rig().start(Fields.NO_SUGGESTIONS))).isTrue()
        assertThat(shown(Rig().start(settings = KeyboardSettings(typing = TypingSettings(suggestionsEnabled = false))))).isTrue()
        (Fields.SECRET + Fields.NUMERIC + Fields.ADDRESS + Fields.RAW_KEYS).forEach { field ->
            assertThat(shown(Rig().start(field))).isFalse()
        }
    }

    @Test
    fun `the key does nothing in a password, number or address field`() {
        (Fields.SECRET + Fields.NUMERIC + Fields.ADDRESS + Fields.RAW_KEYS).forEach { field ->
            val rig = Rig().start(field).dateKey()

            assertThat(rig.choices).isEmpty()
            assertThat(rig.state.strip.mode).isNotEqualTo(StripMode.CHOICES)
            assertThat(rig.text).isEmpty()
        }
    }
}
