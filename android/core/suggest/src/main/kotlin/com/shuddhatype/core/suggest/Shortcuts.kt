package com.shuddhatype.core.suggest

import kotlinx.coroutines.flow.Flow

/** A user text expansion: typing [trigger] offers [expansion] ("addr" -> full address). */
data class Shortcut(
    val id: Long = 0,
    val trigger: String,
    val expansion: String,
    val usageCount: Int = 0,
) {
    companion object {
        /** One letter would fire all the time by accident: "a" is a word, and so is "म". */
        const val MIN_TRIGGER_LENGTH = 2
        const val MAX_TRIGGER_LENGTH = 24
        const val MAX_EXPANSION_LENGTH = 2_000

        fun normalizeTrigger(raw: String): String = raw.trim().lowercase()

        /** Null when valid, otherwise the problem to show the user. */
        fun validate(trigger: String, expansion: String): ShortcutError? = when {
            normalizeTrigger(trigger).isEmpty() -> ShortcutError.EMPTY_TRIGGER
            normalizeTrigger(trigger).any { it.isWhitespace() } -> ShortcutError.TRIGGER_HAS_SPACE
            normalizeTrigger(trigger).length < MIN_TRIGGER_LENGTH -> ShortcutError.TRIGGER_TOO_SHORT
            normalizeTrigger(trigger).length > MAX_TRIGGER_LENGTH -> ShortcutError.TRIGGER_TOO_LONG
            expansion.isBlank() -> ShortcutError.EMPTY_EXPANSION
            expansion.length > MAX_EXPANSION_LENGTH -> ShortcutError.EXPANSION_TOO_LONG
            else -> null
        }
    }
}

enum class ShortcutError { EMPTY_TRIGGER, TRIGGER_HAS_SPACE, TRIGGER_TOO_SHORT, TRIGGER_TOO_LONG, EMPTY_EXPANSION, EXPANSION_TOO_LONG }

interface ShortcutRepository {
    val shortcuts: Flow<List<Shortcut>>
    suspend fun upsert(shortcut: Shortcut): Long
    suspend fun delete(id: Long)
    suspend fun recordUse(id: Long)
}

/** Lock-free lookup table rebuilt whenever the repository emits. */
class ShortcutIndex {
    @Volatile
    private var byTrigger: Map<String, List<Shortcut>> = emptyMap()

    @Volatile
    var all: List<Shortcut> = emptyList()
        private set

    fun update(shortcuts: List<Shortcut>) {
        all = shortcuts.sortedByDescending { it.usageCount }
        byTrigger = all.groupBy { Shortcut.normalizeTrigger(it.trigger) }
    }

    fun match(typed: String): List<Shortcut> =
        if (typed.isEmpty()) emptyList() else byTrigger[Shortcut.normalizeTrigger(typed)].orEmpty()
}
