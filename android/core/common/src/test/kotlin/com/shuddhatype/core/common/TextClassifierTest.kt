package com.shuddhatype.core.common

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TextClassifierTest {
    @Test
    fun detectsSensitiveTokens() {
        assertThat(TextClassifier.looksSensitive("ram@example.com")).isTrue()
        assertThat(TextClassifier.looksSensitive("https://bank.example")).isTrue()
        assertThat(TextClassifier.looksSensitive("483920")).isTrue()
        assertThat(TextClassifier.looksSensitive("98410xxxxx")).isTrue()
        assertThat(TextClassifier.looksSensitive("ab12")).isTrue()
    }

    @Test
    fun ordinaryWordsAreNotSensitive() {
        assertThat(TextClassifier.looksSensitive("namaste")).isFalse()
        assertThat(TextClassifier.looksSensitive("नमस्ते")).isFalse()
        assertThat(TextClassifier.looksSensitive("2nd")).isFalse()
        assertThat(TextClassifier.looksSensitive("5")).isFalse()
        assertThat(TextClassifier.looksSensitive("25")).isFalse()
    }

    @Test
    fun emojiArePicturesAndNothingElse() {
        for (emoji in listOf("😀", "🙏", "❤️", "✌️", "⭐", "☕", "🇳🇵", "🕉️", "👍🏽", "👨‍👩‍👧", "😀😀")) {
            assertThat(TextClassifier.isEmoji(emoji)).isTrue()
        }
        for (text in listOf("", "a", "क", "7", " ", "!", "😀a", "a😀", "😀 ", "😀.", "नमस्ते🙏", "\uFE0F", "\u200D")) {
            assertThat(TextClassifier.isEmoji(text)).isFalse()
        }
    }

    @Test
    fun scriptDetection() {
        assertThat(TextClassifier.containsDevanagari("ke cha")).isFalse()
        assertThat(TextClassifier.containsDevanagari("के छ")).isTrue()
    }
}
