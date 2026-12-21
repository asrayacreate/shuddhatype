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
    fun oneBackspaceTakesOneCharacterOrOneWholeEmoji() {
        val lengths = mapOf(
            "" to 0,
            "a" to 1,
            "ab" to 1,
            "नमस्ते" to 1,
            "क्ष" to 1,
            "x😀" to 2,
            "❤️" to 2,
            "🕉️" to 3,
            "🇳🇵" to 4,
            "🇳🇵🇮🇳" to 4,
            "🇳🇵🇮" to 2,
            "👍🏽" to 4,
            "👨‍👩‍👧" to 8,
            "1️⃣" to 3,
            "🏴\uDB40\uDC67\uDB40\uDC62\uDB40\uDC65\uDB40\uDC6E\uDB40\uDC67\uDB40\uDC7F" to 14,
            "a\uFE0F" to 1,
            "क\u200D" to 1,
            "😀\u200D" to 1,
            "5" to 1,
            "५" to 1,
        )
        for ((text, expected) in lengths) {
            assertThat(TextClassifier.backspaceLength(text)).isEqualTo(expected)
        }
    }

    @Test
    fun scriptDetection() {
        assertThat(TextClassifier.containsDevanagari("ke cha")).isFalse()
        assertThat(TextClassifier.containsDevanagari("के छ")).isTrue()
    }
}
