package com.shuddhatype.core.ime

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.TypingSettings
import com.shuddhatype.core.ime.input.StripMode
import com.shuddhatype.core.ime.privacy.FieldPolicyEvaluator
import org.junit.Test

/**
 * After a Nepali verb the strip offers the same verb as it is said to तँ, तिमी and तपाईं.
 * Nothing in the field changes until one of them is tapped.
 */
class RespectLevelsTest {

    @Test
    fun `a verb put down with the space bar is offered at its other levels`() {
        val rig = Rig().start().type("garyau ")

        assertThat(rig.text).isEqualTo("गर्यौ ")
        assertThat(rig.state.strip.mode).isEqualTo(StripMode.CHOICES)
        assertThat(rig.choices).containsExactly("तपाईं: गर्नुभयो", "तँ: गरिस्").inOrder()
    }

    @Test
    fun `a tap swaps the verb and keeps the space after it`() {
        val rig = Rig().start().type("ma garyau ").pickChoice("तपाईं: गर्नुभयो")

        assertThat(rig.text).isEqualTo("म गर्नुभयो ")
        assertThat(rig.editor.cursor).isEqualTo(rig.text.length)
    }

    @Test
    fun `the other forms stay on offer, so a second tap leads back`() {
        val rig = Rig().start().type("garyau ").pickChoice("तपाईं: गर्नुभयो")
        assertThat(rig.choices).containsExactly("तिमी: गर्यौ", "तँ: गरिस्").inOrder()

        rig.pickChoice("तँ: गरिस्")
        assertThat(rig.text).isEqualTo("गरिस् ")
        assertThat(rig.choices).containsExactly("तपाईं: गर्नुभयो", "तिमी: गर्यौ").inOrder()

        rig.pickChoice("तिमी: गर्यौ")
        assertThat(rig.text).isEqualTo("गर्यौ ")
    }

    @Test
    fun `what was said of someone can be said with respect, and taken back`() {
        val rig = Rig().start().type("garyo ")
        assertThat(rig.choices).containsExactly("उहाँ: गर्नुभयो")

        rig.pickChoice("उहाँ: गर्नुभयो")
        assertThat(rig.text).isEqualTo("गर्नुभयो ")
        assertThat(rig.choices).containsExactly("ऊ: गर्यो")

        rig.pickChoice("ऊ: गर्यो")
        assertThat(rig.text).isEqualTo("गर्यो ")
    }

    @Test
    fun `a mark that ends the verb stays where it is`() {
        val rig = Rig().start().type("garyau?")
        assertThat(rig.text).isEqualTo("गर्यौ?")
        assertThat(rig.choices).containsExactly("तपाईं: गर्नुभयो", "तँ: गरिस्").inOrder()

        rig.pickChoice("तपाईं: गर्नुभयो")
        assertThat(rig.text).isEqualTo("गर्नुभयो?")
    }

    @Test
    fun `a verb tapped on the strip is offered too`() {
        val rig = Rig().start().type("garyau")
        rig.pick("गर्यौ")

        assertThat(rig.text).isEqualTo("गर्यौ ")
        assertThat(rig.choices).containsExactly("तपाईं: गर्नुभयो", "तँ: गरिस्").inOrder()
    }

    @Test
    fun `a verb typed on the Devanagari keys is offered too`() {
        val rig = Rig().start(language = InputLanguage.NEPALI_DEVANAGARI)
        "गर्यौ".forEach { rig.key(it.toString()) }
        rig.space()

        assertThat(rig.text).isEqualTo("गर्यौ ")
        assertThat(rig.choices).containsExactly("तपाईं: गर्नुभयो", "तँ: गरिस्").inOrder()
    }

    @Test
    fun `a request is offered in its plain forms`() {
        // The Roman keys write no halant at the end of a word.
        val rig = Rig().start().type("basnuhos ")
        assertThat(rig.text).isEqualTo("बस्नुहोस ")
        assertThat(rig.choices).containsExactly("तिमी: बस", "तँ: बस्").inOrder()

        rig.pickChoice("तिमी: बस")
        assertThat(rig.text).isEqualTo("बस ")
        // The way back is the word exactly as it was typed.
        assertThat(rig.choices).containsExactly("तपाईं: बस्नुहोस", "तँ: बस्").inOrder()
    }

    // ---- When nothing is offered -----------------------------------------------------------

    @Test
    fun `a word that is no verb keeps the strip for words`() {
        val rig = Rig().start().type("namaste ")

        assertThat(rig.state.strip.mode).isEqualTo(StripMode.SUGGESTIONS)
        assertThat(rig.choices).isEmpty()
    }

    @Test
    fun `verbs that are said of things are left alone`() {
        assertThat(Rig().start().type("parchha ").choices).isEmpty()
        assertThat(Rig().start().type("laagyo ").choices).isEmpty()
        assertThat(Rig().start().type("hunchha ").choices).isEmpty()
    }

    @Test
    fun `typing on takes the offer away`() {
        val rig = Rig().start().type("garyau ")
        assertThat(rig.choices).isNotEmpty()

        rig.type("m")
        assertThat(rig.choices).isEmpty()
        assertThat(rig.state.strip.mode).isEqualTo(StripMode.SUGGESTIONS)
        assertThat(rig.type("a ").text).isEqualTo("गर्यौ म ")
    }

    @Test
    fun `backspace takes the offer away`() {
        val rig = Rig().start().type("garyau ").backspace()

        assertThat(rig.text).isEqualTo("गर्यौ")
        assertThat(rig.choices).isEmpty()
    }

    @Test
    fun `a second space takes the offer away`() {
        val rig = Rig().start().type("garyau ")
        rig.now += 5_000
        rig.space()

        assertThat(rig.text).isEqualTo("गर्यौ  ")
        assertThat(rig.choices).isEmpty()
    }

    @Test
    fun `the offer goes when the cursor leaves the verb`() {
        val rig = Rig().start().type("ma garyau ")
        assertThat(rig.choices).isNotEmpty()

        rig.moveCursorTo(1)
        assertThat(rig.choices).isEmpty()
        assertThat(rig.text).isEqualTo("म गर्यौ ")
    }

    @Test
    fun `news of the keyboard's own edit keeps the offer`() {
        val rig = Rig().start().type("garyau ")
        val end = rig.text.length

        rig.controller.onSelectionChanged(end, end, -1, -1)
        assertThat(rig.choices).containsExactly("तपाईं: गर्नुभयो", "तँ: गरिस्").inOrder()
    }

    @Test
    fun `a tap changes nothing once the app has changed the text`() {
        val rig = Rig().start().type("garyau ")
        // The app rewrites its field without telling the keyboard.
        rig.editor.text.setLength(0)
        rig.editor.text.append("अर्कै कुरा ")
        rig.editor.cursor = rig.editor.text.length

        rig.pickChoice("तपाईं: गर्नुभयो")
        assertThat(rig.text).isEqualTo("अर्कै कुरा ")
        assertThat(rig.choices).isEmpty()
    }

    @Test
    fun `nothing is offered in English`() {
        val rig = Rig().start(language = InputLanguage.ENGLISH).type("gar ")

        assertThat(rig.choices).isEmpty()
    }

    @Test
    fun `the switch in settings turns the offers off`() {
        val off = KeyboardSettings(typing = TypingSettings(respectLevels = false))
        val rig = Rig().start(settings = off).type("garyau ")

        assertThat(rig.text).isEqualTo("गर्यौ ")
        assertThat(rig.choices).isEmpty()
    }

    @Test
    fun `turning the switch off takes a standing offer away`() {
        val rig = Rig().start().type("garyau ")
        assertThat(rig.choices).isNotEmpty()

        val off = KeyboardSettings(typing = TypingSettings(respectLevels = false))
        rig.controller.onSettingsChanged(off, FieldPolicyEvaluator.evaluate(Fields.TEXT, off))
        assertThat(rig.choices).isEmpty()
    }

    @Test
    fun `the offers do not depend on word suggestions`() {
        val quiet = KeyboardSettings(typing = TypingSettings(suggestionsEnabled = false))
        val rig = Rig().start(settings = quiet).type("garyau ")

        assertThat(rig.choices).containsExactly("तपाईं: गर्नुभयो", "तँ: गरिस्").inOrder()
    }

    @Test
    fun `nothing is offered where a password, a number or an address is typed`() {
        for (field in Fields.SECRET + Fields.ADDRESS + Fields.NUMERIC + Fields.RAW_KEYS) {
            val rig = Rig().start(field).type("garyau ")

            assertThat(rig.choices).isEmpty()
            assertThat(rig.state.strip.mode).isNotEqualTo(StripMode.CHOICES)
        }
    }

    // ---- Learning --------------------------------------------------------------------------

    @Test
    fun `the form the user settled on is the one that is learned`() {
        val rig = Rig().start().type("ma garyau ").pickChoice("तपाईं: गर्नुभयो")
        assertThat(rig.learnedWords).doesNotContain("गर्यौ")

        rig.type("ma ")
        assertThat(rig.text).isEqualTo("म गर्नुभयो म ")
        assertThat(rig.learned).contains(Learned("गर्नुभयो", "म", null))
        assertThat(rig.learnedWords).doesNotContain("गर्यौ")
    }

    @Test
    fun `going back and forth learns only the last form`() {
        val rig = Rig().start().type("garyau ")
            .pickChoice("तपाईं: गर्नुभयो")
            .pickChoice("तिमी: गर्यौ")
            .pickChoice("तँ: गरिस्")
            .type("ma ")

        assertThat(rig.learnedWords.filter { it != "म" }).containsExactly("गरिस्")
    }

    @Test
    fun `a verb left as it was typed is learned as before`() {
        val rig = Rig().start().type("garyau ma ")

        assertThat(rig.learnedWords).contains("गर्यौ")
    }

    @Test
    fun `a swap after a mark is learned once the sentence goes on`() {
        val rig = Rig().start().type("garyau?").pickChoice("तपाईं: गर्नुभयो")
        assertThat(rig.learnedWords).isEmpty()

        rig.space()
        assertThat(rig.learnedWords).containsExactly("गर्नुभयो")
    }

    @Test
    fun `nothing is learned from a private tab, though the offer is made`() {
        val rig = Rig().start(Fields.PRIVATE_TAB).type("garyau ")
        assertThat(rig.choices).isNotEmpty()

        rig.pickChoice("तपाईं: गर्नुभयो").type("ma ")
        assertThat(rig.text).isEqualTo("गर्नुभयो म ")
        assertThat(rig.learned).isEmpty()
    }

    @Test
    fun `the next word is predicted from the form that stands in the field`() {
        // A word is learned once the key after it shows that it was a whole word.
        val rig = Rig().start().type("garyau ").pickChoice("तपाईं: गर्नुभयो").type("ghar m")

        // घर follows गर्नुभयो, the word in the field, not गर्यौ, the word that was typed.
        assertThat(rig.learned.map { it.word to it.previous }).contains("घर" to "गर्नुभयो")
    }
}
