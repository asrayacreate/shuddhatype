package com.shuddhatype.core.ime

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.TypingSettings
import com.shuddhatype.core.ime.input.StripMode
import com.shuddhatype.core.suggest.SuggestionKind
import org.junit.Test

/**
 * A shortcut is a rule the user wrote: a short name, then space, and the long text is there.
 * It is not a guess, so it needs no tap and no word suggestions.
 */
class ShortcutExpansionTest {
    private val company = "प्रेरक मल्टिपर्पोज प्रा. लि., हेटौंडा"

    private val noSuggestions = KeyboardSettings(typing = TypingSettings(suggestionsEnabled = false))
    private val noShortcuts = KeyboardSettings(typing = TypingSettings(shortcutsEnabled = false))

    private fun rig(
        language: InputLanguage,
        settings: KeyboardSettings = KeyboardSettings(),
    ): Rig = Rig().apply { addShortcut(1, "pp", company) }.start(Fields.TEXT, settings, language)

    @Test
    fun `in Roman Nepali the short name and a space give the long text`() {
        val rig = rig(InputLanguage.NEPALI_ROMAN).type("pp")
        // While typing, the word under the cursor stays a word; the strip shows what is coming.
        assertThat(rig.editor.composingText).isNotEqualTo(company)
        assertThat(rig.state.strip.items.first().kind).isEqualTo(SuggestionKind.SHORTCUT)
        assertThat(rig.stripTexts.first()).isEqualTo(company)

        rig.space()
        assertThat(rig.text).isEqualTo("$company ")
        assertThat(rig.usedShortcuts).containsExactly(1L)
    }

    @Test
    fun `the same shortcut works on the English keyboard, whatever the capitals`() {
        assertThat(rig(InputLanguage.ENGLISH).type("pp ").text).isEqualTo("$company ")
        // The first letter of a sentence is capitalised by the keyboard itself.
        val capital = rig(InputLanguage.ENGLISH)
        capital.controller.onKey(com.shuddhatype.core.ime.layout.KeyAction.Input("P"))
        capital.type("p ")
        assertThat(capital.text).isEqualTo("$company ")
    }

    @Test
    fun `a shortcut expands in the middle of a sentence and typing goes on`() {
        val rig = rig(InputLanguage.NEPALI_ROMAN).type("ghar pp ramro ")
        assertThat(rig.text).isEqualTo("घर $company राम्रो ")
        // The long text is not learned as a word, and neither is a pair with it.
        assertThat(rig.learnedWords).doesNotContain(company)
    }

    @Test
    fun `any key that ends the word expands it, not only space`() {
        assertThat(rig(InputLanguage.ENGLISH).type("pp,").text).isEqualTo("$company,")
        assertThat(rig(InputLanguage.ENGLISH).type("pp").enter().text).isEqualTo("$company\n")
    }

    @Test
    fun `letters around the name are not a shortcut`() {
        assertThat(rig(InputLanguage.ENGLISH).type("ppp ").text).doesNotContain(company)
        assertThat(rig(InputLanguage.ENGLISH).type("app ").text).doesNotContain(company)
        assertThat(rig(InputLanguage.ENGLISH).type("p ").text).doesNotContain(company)
    }

    @Test
    fun `a Devanagari name expands on the Devanagari keyboard`() {
        val rig = Rig().apply { addShortcut(4, "ठे", "वडा नं. ४, हेटौंडा") }
            .start(Fields.TEXT, KeyboardSettings(), InputLanguage.NEPALI_DEVANAGARI)
        rig.type("ठे ")
        assertThat(rig.text).isEqualTo("वडा नं. ४, हेटौंडा ")
        assertThat(rig.usedShortcuts).containsExactly(4L)
    }

    @Test
    fun `it expands with word suggestions switched off, and the strip shows what is coming`() {
        for (language in listOf(InputLanguage.NEPALI_ROMAN, InputLanguage.ENGLISH)) {
            val rig = rig(language, noSuggestions).type("pp")
            assertThat(rig.state.strip.mode).isEqualTo(StripMode.SUGGESTIONS)
            assertThat(rig.stripTexts).containsExactly(company)
            // No word suggestions were asked for: the switch is off.
            assertThat(rig.requests).isEmpty()

            rig.space()
            assertThat(rig.text).isEqualTo("$company ")
            assertThat(rig.usedShortcuts).containsExactly(1L)
        }
    }

    @Test
    fun `with word suggestions off other words are left exactly as the rule writes them`() {
        val rig = rig(InputLanguage.NEPALI_ROMAN, noSuggestions).type("ghar ")
        assertThat(rig.text).isEqualTo("घर ")
        assertThat(rig.stripTexts).isEmpty()
        assertThat(rig.usedShortcuts).isEmpty()

        val english = rig(InputLanguage.ENGLISH, noSuggestions).type("teh ")
        assertThat(english.text).isEqualTo("teh ")
    }

    @Test
    fun `with word suggestions off the shortcut can also be tapped`() {
        val rig = rig(InputLanguage.ENGLISH, noSuggestions).type("pp").pick(company)
        assertThat(rig.text).isEqualTo(company)
        assertThat(rig.usedShortcuts).containsExactly(1L)
    }

    @Test
    fun `backspace right after takes the long text back, with suggestions on or off`() {
        for (settings in listOf(KeyboardSettings(), noSuggestions)) {
            val rig = rig(InputLanguage.ENGLISH, settings).type("pp ").backspace()
            assertThat(rig.text).isEqualTo("pp")
            // The second time the letters are kept as they are.
            rig.space()
            assertThat(rig.text).isEqualTo("pp ")
        }
    }

    @Test
    fun `the shortcut switch turns it off`() {
        val rig = rig(InputLanguage.ENGLISH, noShortcuts).type("pp")
        assertThat(rig.stripTexts).doesNotContain(company)
        rig.space()
        assertThat(rig.text).doesNotContain(company)
        assertThat(rig.usedShortcuts).isEmpty()

        val both = KeyboardSettings(typing = TypingSettings(suggestionsEnabled = false, shortcutsEnabled = false))
        assertThat(rig(InputLanguage.ENGLISH, both).type("pp ").text).isEqualTo("pp ")
    }

    @Test
    fun `nothing expands where the text must stay exactly as typed`() {
        val exact = Fields.SECRET + Fields.ADDRESS + Fields.NUMERIC + listOf(Fields.NO_SUGGESTIONS, Fields.LATIN_WANTED, Fields.RAW_KEYS)
        for (field in exact) {
            for (settings in listOf(KeyboardSettings(), noSuggestions)) {
                val rig = Rig().apply { addShortcut(1, "pp", company) }.start(field, settings, InputLanguage.ENGLISH)
                rig.type("pp ").type("pp").enter()
                assertThat(rig.text).doesNotContain(company)
                assertThat(rig.usedShortcuts).isEmpty()
                assertThat(rig.stripTexts).doesNotContain(company)
            }
        }
    }

    @Test
    fun `a field that asks for Latin letters opens in English and corrects nothing`() {
        val rig = Rig().apply { addShortcut(1, "addr", company) }
            .start(Fields.LATIN_WANTED, KeyboardSettings(), InputLanguage.NEPALI_ROMAN)
        assertThat(rig.state.language).isEqualTo(InputLanguage.ENGLISH)
        // The name of a shortcut being typed into the settings form stays what was typed.
        rig.type("addr").enter()
        assertThat(rig.text).startsWith("addr")
        assertThat(rig.text).doesNotContain(company)
        assertThat(rig.learned).isEmpty()

        val misspelt = Rig().start(Fields.LATIN_WANTED, KeyboardSettings(), InputLanguage.ENGLISH).type("teh ")
        assertThat(misspelt.text).isEqualTo("teh ")
    }
}
