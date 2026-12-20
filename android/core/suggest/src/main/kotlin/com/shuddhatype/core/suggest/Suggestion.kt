package com.shuddhatype.core.suggest

import com.shuddhatype.core.common.InputLanguage

enum class SuggestionKind {
    /** Exactly what was typed (Roman letters in Roman Nepali mode). */
    LITERAL,

    /** Rule-based Roman to Devanagari conversion of what was typed. */
    TRANSLITERATION,

    /** Dictionary word matching what was typed. */
    DICTIONARY,

    /** Dictionary or learned word that continues what was typed. */
    COMPLETION,

    /** Spelling correction (English). */
    CORRECTION,

    /** Prediction after a completed word. */
    NEXT_WORD,

    /** User shortcut expansion. */
    SHORTCUT,
}

data class Suggestion(
    val text: String,
    val kind: SuggestionKind,
    val score: Double,
    val shortcutId: Long? = null,
)

data class SuggestionRequest(
    /** The word being typed: Roman letters in Roman Nepali and English modes. */
    val composing: String,
    /** The word committed just before, for next-word context. */
    val previousWord: String?,
    val language: InputLanguage,
    /** False in incognito, sensitive fields or when learning is off. */
    val personalization: Boolean,
    val autoCorrect: Boolean,
    val shortcuts: Boolean,
    val limit: Int = 5,
)

data class SuggestionResult(
    val items: List<Suggestion>,
    /** Index in [items] committed by space or punctuation; null commits the literal text. */
    val defaultIndex: Int?,
) {
    val default: Suggestion? get() = defaultIndex?.let(items::getOrNull)

    companion object {
        val EMPTY = SuggestionResult(emptyList(), null)
    }
}
