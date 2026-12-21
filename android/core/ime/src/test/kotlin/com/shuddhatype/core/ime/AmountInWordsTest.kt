package com.shuddhatype.core.ime

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.TypingSettings
import com.shuddhatype.core.ime.input.StripMode
import org.junit.Test

/** A figure typed in ordinary text is offered written out; picking adds the words after it. */
class AmountInWordsTest {

    private val words = "एक लाख तेइस हजार चार सय छपन्न"

    @Test
    fun `a figure is offered in words, regrouped and in English`() {
        val rig = Rig().start().type("123456")

        assertThat(rig.state.strip.mode).isEqualTo(StripMode.CHOICES)
        assertThat(rig.choices).containsExactly(
            words,
            "$words रुपैयाँ मात्र",
            "१,२३,४५६",
            "One Lakh Twenty Three Thousand Four Hundred Fifty Six",
            "Rupees One Lakh Twenty Three Thousand Four Hundred Fifty Six Only",
        ).inOrder()
        assertThat(rig.text).isEqualTo("123456")
    }

    @Test
    fun `one digit needs no help`() {
        val rig = Rig().start().type("5")

        assertThat(rig.state.strip.mode).isEqualTo(StripMode.SUGGESTIONS)
        assertThat(rig.choices).isEmpty()

        rig.type("0")
        assertThat(rig.choices.first()).isEqualTo("पचास")
    }

    @Test
    fun `the figure grows and shrinks with the keys`() {
        val rig = Rig().start().type("1234")
        assertThat(rig.choices.first()).isEqualTo("एक हजार दुई सय चौँतिस")

        rig.backspace()
        assertThat(rig.text).isEqualTo("123")
        assertThat(rig.choices.first()).isEqualTo("एक सय तेइस")

        rig.backspace(2)
        assertThat(rig.text).isEqualTo("1")
        assertThat(rig.choices).isEmpty()

        rig.type("5")
        assertThat(rig.choices.first()).isEqualTo("पन्ध्र")
    }

    @Test
    fun `picking the words keeps the figure and adds them after it`() {
        val rig = Rig().start().type("123456").pickChoice(words)

        assertThat(rig.text).isEqualTo("123456 $words ")
        assertThat(rig.choices).isEmpty()
        assertThat(rig.state.strip.mode).isEqualTo(StripMode.SUGGESTIONS)
    }

    @Test
    fun `the cheque phrase and the English words are added the same way`() {
        assertThat(Rig().start().type("500").pickChoice("पाँच सय रुपैयाँ मात्र").text).isEqualTo("500 पाँच सय रुपैयाँ मात्र ")
        assertThat(Rig().start().type("500").pickChoice("Five Hundred").text).isEqualTo("500 Five Hundred ")
        assertThat(Rig().start().type("500").pickChoice("Rupees Five Hundred Only").text).isEqualTo("500 Rupees Five Hundred Only ")
    }

    @Test
    fun `picking the regrouped figure replaces the digits`() {
        val rig = Rig().start().type("ru").space().type("545000").pickChoice("५,४५,०००")

        assertThat(rig.text).isEqualTo("रु ५,४५,००० ")
    }

    @Test
    fun `a space inside the figure does not end it`() {
        val rig = Rig().start().type("5 45 000")

        assertThat(rig.text).isEqualTo("5 45 000")
        assertThat(rig.choices.first()).isEqualTo("पाँच लाख पैँतालिस हजार")

        rig.pickChoice("५,४५,०००")
        assertThat(rig.text).isEqualTo("५,४५,००० ")
    }

    @Test
    fun `a space typed after the figure is not doubled by the words`() {
        val rig = Rig().start().type("500 ")
        assertThat(rig.choices).isNotEmpty()

        rig.pickChoice("पाँच सय")
        assertThat(rig.text).isEqualTo("500 पाँच सय ")
    }

    @Test
    fun `two spaces end the figure`() {
        val rig = Rig().start().type("500  ")
        assertThat(rig.choices).isEmpty()

        rig.type("20")
        assertThat(rig.text).isEqualTo("500  20")
        assertThat(rig.choices.first()).isEqualTo("बीस")
    }

    @Test
    fun `backspace over the space inside a figure joins the groups again`() {
        val rig = Rig().start().type("12 3").backspace(2)

        assertThat(rig.text).isEqualTo("12")
        assertThat(rig.choices.first()).isEqualTo("बाह्र")
    }

    @Test
    fun `Devanagari digits are a figure too`() {
        val rig = Rig().start(language = InputLanguage.NEPALI_DEVANAGARI).type("१२३")

        assertThat(rig.choices.first()).isEqualTo("एक सय तेइस")
        rig.pickChoice("एक सय तेइस")
        assertThat(rig.text).isEqualTo("१२३ एक सय तेइस ")
    }

    @Test
    fun `it works in English mode as well`() {
        val rig = Rig().start(language = InputLanguage.ENGLISH).type("total 2500")

        assertThat(rig.choices).contains("Two Thousand Five Hundred")
        rig.pickChoice("Rupees Two Thousand Five Hundred Only")
        assertThat(rig.text).isEqualTo("total 2500 Rupees Two Thousand Five Hundred Only ")
    }

    @Test
    fun `a letter or a punctuation mark ends the figure`() {
        val rig = Rig().start().type("500")
        rig.type("g")
        assertThat(rig.choices).isEmpty()
        assertThat(rig.state.strip.mode).isEqualTo(StripMode.SUGGESTIONS)

        val other = Rig().start().type("500,")
        assertThat(other.choices).isEmpty()
        // "5,000" typed with its comma: the part after the comma is not an amount of its own.
        other.type("000")
        assertThat(other.choices).isEmpty()
    }

    @Test
    fun `enter, the mode key and a cursor swipe end the figure`() {
        assertThat(Rig().start().type("500").enter().choices).isEmpty()

        val mode = Rig().start().type("500")
        mode.controller.onKey(com.shuddhatype.core.ime.layout.KeyAction.NextLanguage)
        assertThat(mode.choices).isEmpty()

        val swipe = Rig().start().type("500")
        swipe.controller.onCursorMove(-1)
        assertThat(swipe.choices).isEmpty()
    }

    @Test
    fun `going to the symbols and back keeps the figure`() {
        val rig = Rig().start().type("12")
        rig.controller.onKey(com.shuddhatype.core.ime.layout.KeyAction.ShowLayer(com.shuddhatype.core.ime.layout.Layer.SYMBOLS))
        rig.type("3")
        rig.controller.onKey(com.shuddhatype.core.ime.layout.KeyAction.ShowLayer(com.shuddhatype.core.ime.layout.Layer.LETTERS))

        assertThat(rig.choices.first()).isEqualTo("एक सय तेइस")
    }

    @Test
    fun `phone and account numbers get nothing`() {
        val rig = Rig().start().type("9841234567")
        assertThat(rig.choices).isEmpty()

        // One digit less is an amount again, as it was while it was being typed.
        rig.backspace()
        assertThat(rig.choices).isNotEmpty()

        assertThat(Rig().start().type("0123").choices).isEmpty()
    }

    @Test
    fun `a very long number is given up and starts nothing new`() {
        val rig = Rig().start().type("1".repeat(40))

        assertThat(rig.text).isEqualTo("1".repeat(40))
        assertThat(rig.choices).isEmpty()
        rig.backspace()
        assertThat(rig.text).isEqualTo("1".repeat(39))
        assertThat(rig.choices).isEmpty()
    }

    @Test
    fun `digits added to a number that was already there are not a figure of their own`() {
        val rig = Rig()
        rig.editor.text.append("2083")
        rig.editor.cursor = 4
        rig.start().type("56")

        assertThat(rig.text).isEqualTo("208356")
        assertThat(rig.choices).isEmpty()
    }

    @Test
    fun `the amount goes away when the cursor leaves the figure`() {
        val rig = Rig().start().type("namaste 500")
        assertThat(rig.choices).isNotEmpty()

        rig.moveCursorTo(2)
        assertThat(rig.choices).isEmpty()
    }

    @Test
    fun `words are never added where the figure no longer is`() {
        val rig = Rig().start().type("namaste 500")
        val before = rig.text
        // The app moved the cursor and has not told the keyboard yet.
        rig.editor.cursor = 0
        rig.controller.onSuggestionPicked(0)

        assertThat(rig.text).isEqualTo(before)
        assertThat(rig.choices).isEmpty()
    }

    @Test
    fun `typing goes on normally after a pick`() {
        val rig = Rig().start().type("500").pickChoice("पाँच सय").type("cha ")

        assertThat(rig.text).isEqualTo("500 पाँच सय छ ")
    }

    @Test
    fun `a full stop after the picked words sits right behind them`() {
        val rig = Rig().start().type("500").pickChoice("पाँच सय").key("।")

        assertThat(rig.text).isEqualTo("500 पाँच सय। ")
    }

    @Test
    fun `a word typed right before the figure is finished first`() {
        val rig = Rig().start().type("ghar25")

        assertThat(rig.text).isEqualTo("घर25")
        assertThat(rig.choices.first()).isEqualTo("पच्चिस")
    }

    @Test
    fun `nothing about an amount is learned`() {
        val rig = Rig().start().type("123456").pickChoice(words).type(" ")

        assertThat(rig.learnedWords).isEmpty()
    }

    @Test
    fun `never in a password, number, phone, date, e-mail or web address field`() {
        (Fields.SECRET + Fields.NUMERIC + Fields.ADDRESS + Fields.RAW_KEYS).forEach { field ->
            val rig = Rig().start(field).type("123456")

            assertThat(rig.choices).isEmpty()
            assertThat(rig.state.strip.mode).isNotEqualTo(StripMode.CHOICES)
            assertThat(rig.text).isEqualTo("123456")
        }
    }

    @Test
    fun `offered in a private tab and in incognito, where nothing is stored anyway`() {
        assertThat(Rig().start(Fields.PRIVATE_TAB).type("500").choices).isNotEmpty()
        assertThat(Rig().start(settings = KeyboardSettings(incognito = true)).type("500").choices).isNotEmpty()
    }

    @Test
    fun `it has its own switch and does not depend on word suggestions`() {
        val off = KeyboardSettings(typing = TypingSettings(amountInWords = false))
        assertThat(Rig().start(settings = off).type("500").choices).isEmpty()

        val noWords = KeyboardSettings(typing = TypingSettings(suggestionsEnabled = false))
        assertThat(Rig().start(settings = noWords).type("500").choices).isNotEmpty()
        assertThat(Rig().start(Fields.NO_SUGGESTIONS).type("500").choices).isNotEmpty()
    }

    @Test
    fun `switching it off while a figure is on screen takes the amount away`() {
        val rig = Rig().start().type("500")
        val off = KeyboardSettings(typing = TypingSettings(amountInWords = false))
        rig.controller.onSettingsChanged(off, com.shuddhatype.core.ime.privacy.FieldPolicyEvaluator.evaluate(Fields.TEXT, off))

        assertThat(rig.choices).isEmpty()
    }
}
