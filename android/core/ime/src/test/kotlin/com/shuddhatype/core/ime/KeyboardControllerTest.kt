package com.shuddhatype.core.ime

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.TypingSettings
import com.shuddhatype.core.gesture.GlideCandidate
import com.shuddhatype.core.ime.input.StripMode
import com.shuddhatype.core.ime.layout.KeyAction
import com.shuddhatype.core.ime.layout.Layer
import com.shuddhatype.core.ime.layout.ShiftState
import com.shuddhatype.core.ime.privacy.EnterAction
import com.shuddhatype.core.suggest.SuggestionKind
import org.junit.Test

class KeyboardControllerTest {
    private fun roman() = Rig().start(language = InputLanguage.NEPALI_ROMAN)
    private fun english() = Rig().start(language = InputLanguage.ENGLISH)
    private fun devanagari() = Rig().start(language = InputLanguage.NEPALI_DEVANAGARI)

    // ---- Roman Nepali ----------------------------------------------------------------------

    @Test
    fun `Roman letters show as Devanagari while the word is typed`() {
        val rig = roman().type("namaste")
        assertThat(rig.editor.composingText).isEqualTo("नमस्ते")
        assertThat(rig.text).isEqualTo("नमस्ते")
    }

    @Test
    fun `space commits the Devanagari word and nothing stays unfinished`() {
        val rig = roman().type("namaste ")
        assertThat(rig.text).isEqualTo("नमस्ते ")
        assertThat(rig.editor.composingText).isEmpty()
    }

    @Test
    fun `the dictionary spelling wins over the letter by letter rule`() {
        val rig = roman().type("ramro")
        assertThat(rig.editor.composingText).isEqualTo("राम्रो")
        assertThat(rig.state.strip.items[rig.state.strip.highlight!!].text).isEqualTo("राम्रो")
        rig.space()
        assertThat(rig.text).isEqualTo("राम्रो ")
    }

    @Test
    fun `the short everyday spellings work`() {
        assertThat(roman().type("xa ").text).isEqualTo("छ ")
        assertThat(roman().type("cha ").text).isEqualTo("छ ")
        assertThat(roman().type("dhanyabad ").text).isEqualTo("धन्यवाद ")
    }

    @Test
    fun `a whole sentence comes out in Devanagari`() {
        assertThat(roman().type("ma nepali ").text).isEqualTo("म नेपाली ")
    }

    @Test
    fun `the Roman spelling stays on offer for English words typed in Nepali mode`() {
        val rig = roman().type("ok")
        assertThat(rig.stripTexts).contains("ok")
        rig.pick("ok")
        assertThat(rig.text).isEqualTo("ok ")
    }

    @Test
    fun `backspace takes one typed letter off the word`() {
        val rig = roman().type("nepali").backspace()
        assertThat(rig.editor.composingText).isEqualTo("नेपाल")
        rig.backspace(5)
        assertThat(rig.text).isEmpty()
        assertThat(rig.editor.composingText).isEmpty()
        assertThat(rig.stripTexts).isEmpty()
    }

    @Test
    fun `a digit or punctuation mark ends the word`() {
        assertThat(roman().type("ghar").key("।").text).isEqualTo("घर।")
        assertThat(roman().type("ghar").key("२").text).isEqualTo("घर२")
    }

    @Test
    fun `picking a suggestion commits it with a space and remembers the choice`() {
        val rig = roman().type("nepal").pick("नेपाली")
        assertThat(rig.text).isEqualTo("नेपाली ")
        assertThat(rig.learned).containsExactly(Learned("नेपाली", null, "nepal"))
        // Next time the same letters prefer the word that was picked.
        rig.type("nepal")
        assertThat(rig.editor.composingText).isEqualTo("नेपाली")
    }

    // ---- English ---------------------------------------------------------------------------

    @Test
    fun `English words are typed as they are`() {
        assertThat(english().type("hello world ").text).isEqualTo("hello world ")
    }

    @Test
    fun `a misspelt English word is corrected on space`() {
        val rig = english().type("helo")
        assertThat(rig.editor.composingText).isEqualTo("helo")
        rig.space()
        assertThat(rig.text).isEqualTo("hello ")
    }

    @Test
    fun `backspace right after a correction puts back what was typed and keeps it`() {
        val rig = english().type("helo ").backspace()
        assertThat(rig.text).isEqualTo("helo")
        assertThat(rig.editor.composingText).isEqualTo("helo")
        rig.space()
        assertThat(rig.text).isEqualTo("helo ")
        // The kept spelling is learned once the user moves on, here by leaving the field.
        rig.controller.onFinishInput()
        assertThat(rig.learnedWords).containsExactly("helo")
    }

    @Test
    fun `a corrected word is learned only once the user has moved on`() {
        val rig = english().type("helo ")
        assertThat(rig.learned).isEmpty()
        rig.type("w")
        assertThat(rig.learnedWords).containsExactly("hello")
    }

    @Test
    fun `auto-correct can be switched off`() {
        val settings = KeyboardSettings(typing = TypingSettings(autoCorrectEnabled = false))
        assertThat(Rig().start(settings = settings, language = InputLanguage.ENGLISH).type("helo ").text).isEqualTo("helo ")
    }

    @Test
    fun `a sentence starts with a capital letter and shift then lets go`() {
        val rig = Rig()
        rig.editor.capital = true
        rig.start(language = InputLanguage.ENGLISH)
        assertThat(rig.state.shift).isEqualTo(ShiftState.ON)
        assertThat(rig.state.layout.shifted).isTrue()
        rig.editor.capital = false
        rig.key("H")
        assertThat(rig.state.shift).isEqualTo(ShiftState.OFF)
    }

    @Test
    fun `shift twice locks capitals and a third press lets go`() {
        val rig = english()
        rig.controller.onKey(KeyAction.Shift)
        assertThat(rig.state.shift).isEqualTo(ShiftState.ON)
        rig.controller.onKey(KeyAction.Shift)
        assertThat(rig.state.shift).isEqualTo(ShiftState.LOCKED)
        rig.key("A").key("B")
        assertThat(rig.state.shift).isEqualTo(ShiftState.LOCKED)
        rig.controller.onKey(KeyAction.Shift)
        assertThat(rig.state.shift).isEqualTo(ShiftState.OFF)
    }

    @Test
    fun `an apostrophe stays inside an English word`() {
        val rig = english().type("don't")
        assertThat(rig.editor.composingText).isEqualTo("don't")
    }

    // ---- Space, enter, punctuation ---------------------------------------------------------

    @Test
    fun `two quick spaces end the sentence`() {
        assertThat(english().type("hello  ").text).isEqualTo("hello. ")
        assertThat(roman().type("ghar  ").text).isEqualTo("घर। ")
    }

    @Test
    fun `two slow spaces stay two spaces`() {
        val rig = english().type("hello ")
        rig.now += 5_000
        rig.space()
        assertThat(rig.text).isEqualTo("hello  ")
    }

    @Test
    fun `the double space rule can be switched off`() {
        val settings = KeyboardSettings(typing = TypingSettings(doubleSpacePeriod = false))
        assertThat(Rig().start(settings = settings, language = InputLanguage.ENGLISH).type("hello  ").text).isEqualTo("hello  ")
    }

    @Test
    fun `a full stop moves in front of the space the keyboard added`() {
        val rig = roman().type("nepal").pick("नेपाल")
        assertThat(rig.text).isEqualTo("नेपाल ")
        rig.key("।")
        assertThat(rig.text).isEqualTo("नेपाल। ")
    }

    @Test
    fun `enter finishes the word and does what the field asks`() {
        val rig = Rig().start(Fields.SEARCH, language = InputLanguage.ENGLISH).type("hello").enter()
        assertThat(rig.text).isEqualTo("hello")
        assertThat(rig.editor.enterActions).containsExactly(EnterAction.SEARCH)
        assertThat(rig.learnedWords).containsExactly("hello")

        val plain = english().type("hello").enter()
        assertThat(plain.text).isEqualTo("hello\n")
    }

    // ---- Devanagari keys -------------------------------------------------------------------

    @Test
    fun `Devanagari keys build a word letter by letter`() {
        val rig = devanagari()
        rig.key("क").key("ा")
        assertThat(rig.editor.composingText).isEqualTo("का")
        rig.key("म").space()
        assertThat(rig.text).isEqualTo("काम ")
    }

    @Test
    fun `the second Devanagari page stays until shift is tapped again`() {
        val rig = devanagari()
        assertThat(rig.state.layout.shifted).isFalse()
        rig.controller.onKey(KeyAction.Shift)
        assertThat(rig.state.layout.shifted).isTrue()
        // Letters of the second page come in runs: typing one does not turn the page back.
        rig.key("न").key("ा").key("म")
        assertThat(rig.state.layout.shifted).isTrue()
        rig.space().key("द")
        assertThat(rig.state.layout.shifted).isTrue()
        rig.controller.onKey(KeyAction.Shift)
        assertThat(rig.state.layout.shifted).isFalse()
        assertThat(rig.text).isEqualTo("नाम द")
    }

    @Test
    fun `the second Devanagari page is left behind by the symbols and by a change of mode`() {
        val rig = devanagari()
        rig.controller.onKey(KeyAction.Shift)
        rig.controller.onKey(KeyAction.ShowLayer(Layer.SYMBOLS))
        rig.controller.onKey(KeyAction.ShowLayer(Layer.LETTERS))
        assertThat(rig.state.layout.shifted).isFalse()

        rig.controller.onKey(KeyAction.Shift)
        rig.controller.onKey(KeyAction.NextLanguage)
        assertThat(rig.state.language).isEqualTo(InputLanguage.NEPALI_ROMAN)
        assertThat(rig.state.layout.shifted).isFalse()
    }

    @Test
    fun `a Devanagari letter from a held key joins the word being typed`() {
        // Holding ज gives ञ, holding ृ gives ऋ: letters, not punctuation.
        val rig = devanagari().key("ज").key("्").key("ञ").key("ा").key("न").space()
        assertThat(rig.text).isEqualTo("ज्ञान ")
        val vowel = devanagari().key("ऋ").key("ष").key("ि").space()
        assertThat(vowel.text).isEqualTo("ऋषि ")
    }

    @Test
    fun `caps lock in English still survives a trip to the symbols`() {
        val rig = english()
        rig.controller.onKey(KeyAction.Shift)
        rig.controller.onKey(KeyAction.Shift)
        assertThat(rig.state.shift).isEqualTo(ShiftState.LOCKED)
        rig.controller.onKey(KeyAction.ShowLayer(Layer.SYMBOLS))
        rig.controller.onKey(KeyAction.ShowLayer(Layer.LETTERS))
        assertThat(rig.state.shift).isEqualTo(ShiftState.LOCKED)
    }

    @Test
    fun `a ready-made conjunct is typed as one key and removed letter by letter`() {
        val rig = devanagari().key("क्ष")
        assertThat(rig.editor.composingText).isEqualTo("क्ष")
        rig.backspace()
        assertThat(rig.editor.composingText).isEqualTo("क्")
    }

    @Test
    fun `Devanagari typing offers dictionary words that continue it`() {
        val rig = devanagari().key("न").key("े")
        assertThat(rig.stripTexts).containsAtLeast("नेपाल", "नेपाली")
        rig.pick("नेपाल")
        assertThat(rig.text).isEqualTo("नेपाल ")
    }

    // ---- Language key ----------------------------------------------------------------------

    @Test
    fun `the mode key goes round Roman Nepali then English then Devanagari and is remembered`() {
        val rig = roman().type("ghar")
        rig.controller.onKey(KeyAction.NextLanguage)
        assertThat(rig.text).isEqualTo("घर")
        assertThat(rig.state.language).isEqualTo(InputLanguage.ENGLISH)
        rig.type(" hello")
        assertThat(rig.text).isEqualTo("घर hello")
        rig.controller.onKey(KeyAction.NextLanguage)
        assertThat(rig.state.language).isEqualTo(InputLanguage.NEPALI_DEVANAGARI)
        rig.controller.onKey(KeyAction.NextLanguage)
        assertThat(rig.state.language).isEqualTo(InputLanguage.NEPALI_ROMAN)
        assertThat(rig.languageChanges)
            .containsExactly(InputLanguage.ENGLISH, InputLanguage.NEPALI_DEVANAGARI, InputLanguage.NEPALI_ROMAN).inOrder()
    }

    @Test
    fun `a mode the user switched off is skipped by the mode key`() {
        val settings = KeyboardSettings(enabledLanguages = setOf(InputLanguage.NEPALI_ROMAN, InputLanguage.ENGLISH))
        val rig = Rig().start(settings = settings, language = InputLanguage.NEPALI_ROMAN)
        rig.controller.onKey(KeyAction.NextLanguage)
        assertThat(rig.state.language).isEqualTo(InputLanguage.ENGLISH)
        rig.controller.onKey(KeyAction.NextLanguage)
        assertThat(rig.state.language).isEqualTo(InputLanguage.NEPALI_ROMAN)
    }

    @Test
    fun `a symbol from a held key finishes the word first`() {
        // What the key view sends when "h" is held: the "!" in its corner.
        val rig = roman().type("namaste").key("!")
        assertThat(rig.text).isEqualTo("नमस्ते!")
        rig.type(" ghar").key("?")
        assertThat(rig.text).isEqualTo("नमस्ते! घर?")
        val english = english().type("hello").key("@")
        assertThat(english.text).isEqualTo("hello@")
    }

    @Test
    fun `direct Devanagari gets Nepali digits and Roman Nepali only when asked`() {
        assertThat(roman().state.layout.nepaliDigits).isFalse()
        assertThat(english().state.layout.nepaliDigits).isFalse()
        assertThat(Rig().start(language = InputLanguage.NEPALI_DEVANAGARI).state.layout.nepaliDigits).isTrue()

        val asked = KeyboardSettings().let { it.copy(typing = it.typing.copy(nepaliDigits = true)) }
        assertThat(Rig().start(settings = asked, language = InputLanguage.NEPALI_ROMAN).state.layout.nepaliDigits).isTrue()
        assertThat(Rig().start(settings = asked, language = InputLanguage.ENGLISH).state.layout.nepaliDigits).isFalse()
        // Addresses and passwords are read by machines: plain digits whatever the mode.
        assertThat(Rig().start(Fields.EMAIL, asked, InputLanguage.NEPALI_DEVANAGARI).state.layout.nepaliDigits).isFalse()
        assertThat(Rig().start(Fields.PASSWORD, asked).state.layout.nepaliDigits).isFalse()
    }

    @Test
    fun `the symbols key shows symbols and comes back`() {
        val rig = english()
        rig.controller.onKey(KeyAction.ShowLayer(Layer.SYMBOLS))
        assertThat(rig.state.layout.layer).isEqualTo(Layer.SYMBOLS)
        assertThat(rig.state.glideAllowed).isFalse()
        rig.controller.onKey(KeyAction.ShowLayer(Layer.LETTERS))
        assertThat(rig.state.layout.layer).isEqualTo(Layer.LETTERS)
        assertThat(rig.state.glideAllowed).isTrue()
    }

    // ---- Shortcuts -------------------------------------------------------------------------

    @Test
    fun `a shortcut expands on space and is not learned as a word`() {
        val rig = english()
        rig.addShortcut(7, "addr", "काठमाडौं, नेपाल")
        rig.type("addr")
        assertThat(rig.state.strip.items.first().kind).isEqualTo(SuggestionKind.SHORTCUT)
        rig.space()
        assertThat(rig.text).isEqualTo("काठमाडौं, नेपाल ")
        assertThat(rig.usedShortcuts).containsExactly(7L)
        rig.type("x")
        assertThat(rig.learned).isEmpty()
    }

    @Test
    fun `backspace right after a shortcut puts the typed letters back`() {
        val rig = english()
        rig.addShortcut(7, "addr", "काठमाडौं, नेपाल")
        rig.type("addr ").backspace()
        assertThat(rig.text).isEqualTo("addr")
        rig.space()
        assertThat(rig.text).isEqualTo("addr ")
    }

    @Test
    fun `a shortcut can be tapped in the strip`() {
        val rig = roman()
        rig.addShortcut(3, "gm", "शुभ प्रभात")
        rig.type("gm").pick("शुभ प्रभात")
        assertThat(rig.text).isEqualTo("शुभ प्रभात")
        assertThat(rig.usedShortcuts).containsExactly(3L)
        assertThat(rig.learned).isEmpty()
    }

    // ---- Learning and next word ------------------------------------------------------------

    @Test
    fun `typed words are learned together with the word before`() {
        val rig = roman().type("nepali ghar ")
        rig.type("x")
        assertThat(rig.learned.map { it.word to it.previous }).containsExactly("नेपाली" to null, "घर" to "नेपाली").inOrder()
    }

    @Test
    fun `after a word the strip offers the word that usually follows`() {
        val rig = roman().type("nepali ghar nepali ghar nepali ")
        assertThat(rig.stripTexts).contains("घर")
        assertThat(rig.state.strip.highlight).isNull()
        rig.pick("घर")
        assertThat(rig.text).isEqualTo("नेपाली घर नेपाली घर नेपाली घर ")
    }

    @Test
    fun `next word offers can be switched off`() {
        val settings = KeyboardSettings(typing = TypingSettings(nextWordPrediction = false))
        val rig = Rig().start(settings = settings, language = InputLanguage.NEPALI_ROMAN).type("nepali ghar nepali ghar nepali ")
        assertThat(rig.stripTexts).isEmpty()
    }

    @Test
    fun `learning can be switched off`() {
        val settings = KeyboardSettings(typing = TypingSettings(learningEnabled = false))
        val rig = Rig().start(settings = settings, language = InputLanguage.ENGLISH).type("hello world this ")
        rig.type("x ")
        assertThat(rig.learned).isEmpty()
    }

    // ---- Late or lost suggestions ----------------------------------------------------------

    @Test
    fun `space still commits the right word when suggestions have not arrived yet`() {
        val rig = roman()
        rig.answerAtOnce = false
        rig.type("ramro ")
        assertThat(rig.text).isEqualTo("राम्रो ")
    }

    @Test
    fun `an answer for an older word is ignored`() {
        val rig = roman()
        rig.answerAtOnce = false
        rig.type("ghar ")
        val old = rig.requests.last()
        rig.type("ma")
        rig.deliver(old)
        assertThat(rig.editor.composingText).isEqualTo("म")
        rig.deliver()
        assertThat(rig.stripTexts).contains("म")
    }

    // ---- Cursor moved ----------------------------------------------------------------------

    @Test
    fun `a tap elsewhere leaves the word as it stands and starts afresh`() {
        val rig = roman().type("ghar")
        rig.editor.cursor = 0
        rig.controller.onSelectionChanged(0, 0, rig.editor.composingStart, rig.editor.composingEnd)
        assertThat(rig.editor.composingText).isEmpty()
        assertThat(rig.text).isEqualTo("घर")
        assertThat(rig.stripTexts).isEmpty()
        rig.type("ma ")
        assertThat(rig.text).isEqualTo("म घर")
    }

    @Test
    fun `the keyboard's own cursor updates do not disturb the word`() {
        val rig = roman().type("gha")
        rig.controller.onSelectionChanged(rig.editor.cursor, rig.editor.cursor, rig.editor.composingStart, rig.editor.composingEnd)
        // Late news about an earlier edit carries no composing span.
        rig.controller.onSelectionChanged(rig.editor.cursor, rig.editor.cursor, -1, -1)
        rig.type("r ")
        assertThat(rig.text).isEqualTo("घर ")
    }

    @Test
    fun `when the app clears the field the unfinished word is dropped`() {
        val rig = english().type("hel")
        rig.editor.text.setLength(0)
        rig.editor.cursor = 0
        rig.editor.finishComposing()
        rig.controller.onSelectionChanged(0, 0, -1, -1)
        rig.type("world ")
        assertThat(rig.text).isEqualTo("world ")
    }

    @Test
    fun `swiping the space bar moves the cursor after finishing the word`() {
        val rig = english().type("hello")
        rig.controller.onCursorMove(-2)
        assertThat(rig.editor.composingText).isEmpty()
        assertThat(rig.editor.cursor).isEqualTo(3)
    }

    // ---- Glide typing ----------------------------------------------------------------------

    private val glided = listOf(
        GlideCandidate("नमस्ते", "namaste", 0.9),
        GlideCandidate("नेपाल", "nepal", 0.5),
        GlideCandidate("नेपाली", "nepali", 0.4),
    )

    @Test
    fun `a glide types the best word and offers the others`() {
        val rig = roman()
        rig.controller.onGlide(glided)
        assertThat(rig.text).isEqualTo("नमस्ते")
        assertThat(rig.stripTexts).containsExactly("नेपाल", "नेपाली").inOrder()
        rig.pick("नेपाल")
        assertThat(rig.text).isEqualTo("नेपाल")
    }

    @Test
    fun `glided words are spaced apart and learned as whole words`() {
        val rig = roman()
        rig.controller.onGlide(glided)
        rig.controller.onGlide(listOf(GlideCandidate("घर", "ghar", 0.8)))
        assertThat(rig.text).isEqualTo("नमस्ते घर")
        rig.type("ma")
        assertThat(rig.text).isEqualTo("नमस्ते घर म")
        assertThat(rig.learnedWords).containsExactly("नमस्ते", "घर").inOrder()
    }

    @Test
    fun `backspace right after a glide removes the whole word and nothing is learned`() {
        val rig = roman().type("ma ")
        rig.controller.onGlide(glided)
        rig.backspace()
        assertThat(rig.text).isEqualTo("म ")
        rig.type("ghar ")
        assertThat(rig.learnedWords).doesNotContain("नमस्ते")
    }

    @Test
    fun `a glide is ignored where the field does not allow it`() {
        val rig = Rig().start(Fields.PASSWORD)
        rig.controller.onGlide(glided)
        assertThat(rig.text).isEmpty()
    }

    // ---- Voice typing ----------------------------------------------------------------------

    @Test
    fun `dictation shows a preview then commits the sentence and learns only safe words`() {
        val rig = roman().type("ghar")
        assertThat(rig.controller.onVoiceStarting()).isTrue()
        assertThat(rig.text).isEqualTo("घर")
        rig.controller.onVoicePartial("नमस्ते")
        assertThat(rig.text).isEqualTo("घर नमस्ते")
        assertThat(rig.editor.composingText).isEqualTo(" नमस्ते")
        rig.controller.onVoiceFinal("नमस्ते नेपाल 9841234567", listOf("नमस्ते", "नेपाल"))
        assertThat(rig.text).isEqualTo("घर नमस्ते नेपाल 9841234567")
        assertThat(rig.editor.composingText).isEmpty()
        assertThat(rig.learnedWords).containsExactly("नमस्ते", "नेपाल").inOrder()
    }

    @Test
    fun `dictated words go in even when the speech service sends no preview`() {
        // The path a phone takes when its service only ever sends the final sentence.
        val rig = roman().type("ghar")
        rig.controller.onVoiceStarting()
        rig.controller.onVoiceFinal("नमस्ते", listOf("नमस्ते"))
        assertThat(rig.text).isEqualTo("घर नमस्ते")
        assertThat(rig.editor.composingText).isEmpty()
    }

    @Test
    fun `each newer hypothesis replaces the one before it`() {
        val rig = english()
        rig.controller.onVoiceStarting()
        rig.controller.onVoicePartial("hello")
        rig.controller.onVoicePartial("hello wor")
        rig.controller.onVoicePartial("")
        assertThat(rig.text).isEqualTo("hello wor")
        rig.controller.onVoiceFinal("hello world", listOf("hello", "world"))
        assertThat(rig.text).isEqualTo("hello world")
    }

    @Test
    fun `a dictation that ends without a final sentence keeps the words that were shown`() {
        val rig = english()
        rig.controller.onVoiceStarting()
        rig.controller.onVoicePartial("hello wor")
        rig.controller.onVoiceEnded()
        assertThat(rig.text).isEqualTo("hello wor")
        assertThat(rig.editor.composingText).isEmpty()
        // Nothing arriving afterwards is typed: the dictation is over.
        rig.controller.onVoicePartial("late")
        rig.controller.onVoiceFinal("late", listOf("late"))
        assertThat(rig.text).isEqualTo("hello wor")
        // And nothing unconfirmed is learned.
        assertThat(rig.learned).isEmpty()
    }

    @Test
    fun `the space before dictated words is decided where the cursor is when they arrive`() {
        val rig = english()
        rig.editor.text.append("one two")
        rig.editor.cursor = 7
        rig.controller.onVoiceStarting()
        // The user taps just after "one " before saying anything.
        rig.editor.cursor = 4
        rig.controller.onSelectionChanged(4, 4, -1, -1)
        rig.controller.onVoiceFinal("big", listOf("big"))
        assertThat(rig.text).isEqualTo("one bigtwo")
        assertThat(rig.dictationInterruptions).isEqualTo(0)
    }

    @Test
    fun `moving the cursor while dictated words are shown ends the dictation and keeps them`() {
        val rig = english()
        rig.editor.text.append("start")
        rig.editor.cursor = 5
        rig.controller.onVoiceStarting()
        rig.controller.onVoicePartial("hello")
        assertThat(rig.text).isEqualTo("start hello")
        // The app reports the cursor back at the start while the preview is still marked.
        rig.editor.cursor = 0
        rig.controller.onSelectionChanged(0, 0, rig.editor.composingStart, rig.editor.composingEnd)
        assertThat(rig.dictationInterruptions).isEqualTo(1)
        assertThat(rig.editor.composingText).isEmpty()
        rig.controller.onVoicePartial("hello again")
        rig.controller.onVoiceFinal("hello again", listOf("hello", "again"))
        assertThat(rig.text).isEqualTo("start hello")
    }

    @Test
    fun `the app echoing the preview back is not mistaken for a cursor move`() {
        val rig = english()
        rig.controller.onVoiceStarting()
        rig.controller.onVoicePartial("hello")
        // What a normal editor reports after the preview is set: cursor at the end of it.
        rig.controller.onSelectionChanged(5, 5, 0, 5)
        // What an editor that hides its composing span reports.
        rig.controller.onSelectionChanged(5, 5, -1, -1)
        assertThat(rig.dictationInterruptions).isEqualTo(0)
        rig.controller.onVoiceFinal("hello world", listOf("hello", "world"))
        assertThat(rig.text).isEqualTo("hello world")
    }

    @Test
    fun `dictation never starts in a secret or address field`() {
        (Fields.SECRET + Fields.ADDRESS + Fields.NUMERIC).forEach { field ->
            val rig = Rig().start(field)
            assertThat(rig.controller.onVoiceStarting()).isFalse()
            rig.controller.onVoicePartial("secret")
            rig.controller.onVoiceFinal("secret", listOf("secret"))
            assertThat(rig.text).isEmpty()
            assertThat(rig.learned).isEmpty()
        }
    }
}
