package com.shuddhatype.core.suggest

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.transliteration.PhoneticKey
import com.shuddhatype.core.transliteration.RomanToDevanagari
import org.junit.Test

class SuggestionEngineTest {
    private var now = 1_000_000_000L
    private val personal = PersonalModel(clock = { now })
    private val shortcuts = ShortcutIndex()
    private val engine = DefaultSuggestionEngine(TestLexicons.provider, RomanToDevanagari(), personal, shortcuts)

    private fun suggest(
        typed: String,
        language: InputLanguage = InputLanguage.NEPALI_ROMAN,
        autoCorrect: Boolean = true,
        personalization: Boolean = true,
        previous: String? = null,
    ) = engine.suggest(
        SuggestionRequest(
            composing = typed,
            previousWord = previous,
            language = language,
            personalization = personalization,
            autoCorrect = autoCorrect,
            shortcuts = true,
        ),
    )

    @Test fun chatSpellingsResolveToDictionaryWords() {
        assertThat(suggest("ramro").default?.text).isEqualTo("राम्रो")
        assertThat(suggest("dhanyabad").default?.text).isEqualTo("धन्यवाद")
        assertThat(suggest("xa").default?.text).isEqualTo("छ")
        assertThat(suggest("cha").default?.text).isEqualTo("छ")
        assertThat(suggest("hunuhuncha").default?.text).isEqualTo("हुनुहुन्छ")
        assertThat(suggest("tapai").default?.text).isEqualTo("तपाईं")
    }

    @Test fun romanAliasFindsWord() {
        assertThat(suggest("kathmandu").default?.text).isEqualTo("काठमाडौं")
    }

    @Test fun unknownWordFallsBackToTransliteration() {
        val result = suggest("blorf")
        assertThat(result.default?.text).isEqualTo("ब्लोर्फ")
        assertThat(result.default?.kind).isEqualTo(SuggestionKind.TRANSLITERATION)
        assertThat(result.items.map { it.text }).contains("blorf")
    }

    @Test fun autoCorrectOffCommitsLiteralConversion() {
        assertThat(suggest("ramro", autoCorrect = false).default?.text).isEqualTo("रम्रो")
    }

    @Test fun completionsWhileTyping() {
        assertThat(suggest("namas").items.map { it.text }).contains("नमस्ते")
    }

    @Test fun learnedChoiceOverridesDictionaryFrequency() {
        assertThat(suggest("ram").default?.text).isEqualTo("राम")
        repeat(5) { personal.learn("रम", previous = null, phoneticKey = PhoneticKey.fromRoman("ram")) }
        assertThat(suggest("ram").default?.text).isEqualTo("रम")
        assertThat(suggest("ram", personalization = false).default?.text).isEqualTo("राम")
    }

    @Test fun englishCorrectionAndCompletion() {
        val teh = suggest("teh", language = InputLanguage.ENGLISH)
        assertThat(teh.default?.text).isEqualTo("the")
        assertThat(teh.default?.kind).isEqualTo(SuggestionKind.CORRECTION)
        assertThat(suggest("teh", language = InputLanguage.ENGLISH, autoCorrect = false).default?.text).isEqualTo("teh")

        val hel = suggest("Hel", language = InputLanguage.ENGLISH)
        assertThat(hel.items.map { it.text }).containsAtLeast("Hello", "Help")
        assertThat(hel.default?.text).isEqualTo("Hel")
    }

    @Test fun knownEnglishWordIsNotCorrected() {
        assertThat(suggest("word", language = InputLanguage.ENGLISH).default?.text).isEqualTo("word")
    }

    @Test fun shortcutIsOfferedFirstButNotAutoCommitted() {
        shortcuts.update(listOf(Shortcut(id = 7, trigger = "Addr", expansion = "Baneshwor, Kathmandu")))
        val result = suggest("addr", language = InputLanguage.ENGLISH)
        assertThat(result.items.first().kind).isEqualTo(SuggestionKind.SHORTCUT)
        assertThat(result.items.first().shortcutId).isEqualTo(7)
        assertThat(result.default?.kind).isNotEqualTo(SuggestionKind.SHORTCUT)
    }

    @Test fun shortcutIsFoundByAPlainLookupWhateverTheCase() {
        shortcuts.update(listOf(Shortcut(id = 7, trigger = "pp", expansion = "Prerak Multipurpose Pvt. Ltd.")))
        assertThat(engine.shortcut("pp")?.id).isEqualTo(7)
        assertThat(engine.shortcut("PP")?.expansion).isEqualTo("Prerak Multipurpose Pvt. Ltd.")
        assertThat(engine.shortcut("Pp")?.id).isEqualTo(7)
        assertThat(engine.shortcut("p")).isNull()
        assertThat(engine.shortcut("ppp")).isNull()
        assertThat(engine.shortcut("")).isNull()
    }

    @Test fun aShortcutNameNeedsTwoCharactersAndNoSpace() {
        assertThat(Shortcut.validate("pp", "text")).isNull()
        assertThat(Shortcut.validate("के", "text")).isNull()
        assertThat(Shortcut.validate("a", "text")).isEqualTo(ShortcutError.TRIGGER_TOO_SHORT)
        assertThat(Shortcut.validate(" a ", "text")).isEqualTo(ShortcutError.TRIGGER_TOO_SHORT)
        assertThat(Shortcut.validate("", "text")).isEqualTo(ShortcutError.EMPTY_TRIGGER)
        assertThat(Shortcut.validate("a b", "text")).isEqualTo(ShortcutError.TRIGGER_HAS_SPACE)
        assertThat(Shortcut.validate("x".repeat(Shortcut.MAX_TRIGGER_LENGTH + 1), "text")).isEqualTo(ShortcutError.TRIGGER_TOO_LONG)
        assertThat(Shortcut.validate("pp", " ")).isEqualTo(ShortcutError.EMPTY_EXPANSION)
    }

    @Test fun nextWordPredictionUsesLearnedBigrams() {
        personal.learn("कस्तो", previous = "तपाईं", phoneticKey = null)
        personal.learn("कस्तो", previous = "तपाईं", phoneticKey = null)
        personal.learn("राम्रो", previous = "तपाईं", phoneticKey = null)
        val next = engine.predictNext("तपाईं", InputLanguage.NEPALI_ROMAN, personalization = true, limit = 3)
        assertThat(next.map { it.text }).containsExactly("कस्तो", "राम्रो").inOrder()
        assertThat(engine.predictNext("तपाईं", InputLanguage.NEPALI_ROMAN, personalization = false, limit = 3)).isEmpty()
    }

    @Test fun devanagariModeCompletes() {
        val result = suggest("नम", language = InputLanguage.NEPALI_DEVANAGARI)
        assertThat(result.default?.text).isEqualTo("नम")
        assertThat(result.items.map { it.text }).contains("नमस्ते")
    }
}
