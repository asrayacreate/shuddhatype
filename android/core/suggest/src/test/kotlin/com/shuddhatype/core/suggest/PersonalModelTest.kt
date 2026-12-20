package com.shuddhatype.core.suggest

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.ln

class PersonalModelTest {
    private var now = 0L
    private val model = PersonalModel(clock = { now }, halfLifeMillis = 1_000)

    @Test fun countsDecayWithHalfLife() {
        repeat(4) { model.learn("नमस्ते", null, null) }
        assertThat(model.wordScore("नमस्ते")).isWithin(1e-9).of(ln(5.0))
        now = 1_000
        assertThat(model.wordScore("नमस्ते")).isWithin(1e-9).of(ln(3.0))
    }

    @Test fun sensitiveTokensAreNeverLearned() {
        assertThat(model.learn("483920", null, null)).isEmpty()
        assertThat(model.learn("ram@example.com", null, null)).isEmpty()
        assertThat(model.learn("x", null, null)).isEmpty()
        assertThat(model.wordCount).isEqualTo(0)
    }

    @Test fun learnProducesEventsForWordBigramAndRomanChoice() {
        val events = model.learn("राम्रो", previous = "धेरै", phoneticKey = "ramro")
        assertThat(events.map { it::class }).containsExactly(
            LearningEvent.WordUsed::class,
            LearningEvent.BigramUsed::class,
            LearningEvent.RomanChosen::class,
        )
    }

    @Test fun forgetRemovesWordEverywhere() {
        model.learn("राम्रो", previous = "धेरै", phoneticKey = "ramro")
        model.forget("राम्रो")
        assertThat(model.wordScore("राम्रो")).isEqualTo(0.0)
        assertThat(model.bigramScore("धेरै", "राम्रो")).isEqualTo(0.0)
        assertThat(model.romanChoicesFor("ramro")).isEmpty()
    }

    @Test fun loadReplacesState() {
        model.learn("old", null, null)
        model.load(PersonalSnapshot(words = listOf(WordStat("new", UsageStat(3, 0)))))
        assertThat(model.wordScore("old")).isEqualTo(0.0)
        assertThat(model.wordsWithPrefix("ne", 5).map { it.first }).containsExactly("new")
    }
}
