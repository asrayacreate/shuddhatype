package com.shuddhatype.data.storage

import com.shuddhatype.core.common.TextClassifier
import com.shuddhatype.core.suggest.LearningEvent
import com.shuddhatype.core.suggest.LearningFilter
import com.shuddhatype.core.suggest.Shortcut
import com.shuddhatype.core.suggest.ShortcutError

/**
 * The single place that decides what may be written to disk. The keyboard already filters
 * what it learns; this is the second check at the storage door, so a mistake elsewhere still
 * cannot put a code, an e-mail address or a link into a file.
 */
internal object PersistencePolicy {
    private const val MAX_PHONETIC_KEY_LENGTH = 48

    fun isLearnableWord(word: String): Boolean = LearningFilter.canLearn(word)

    /** Phonetic keys are short runs of a-z; anything else is not a key the keyboard made. */
    fun isValidPhoneticKey(key: String): Boolean =
        key.isNotEmpty() && key.length <= MAX_PHONETIC_KEY_LENGTH && key.all { it in 'a'..'z' }

    fun accepts(event: LearningEvent): Boolean = event.atMillis > 0 && when (event) {
        is LearningEvent.WordUsed -> isLearnableWord(event.word)
        is LearningEvent.BigramUsed -> isLearnableWord(event.previous) && isLearnableWord(event.word)
        is LearningEvent.RomanChosen -> isValidPhoneticKey(event.phoneticKey) && isLearnableWord(event.word)
    }

    /**
     * True when [text] holds an e-mail address, a link, or digits that look like a code, PIN,
     * phone or card number, written together or split by spaces, dashes or dots.
     */
    fun containsSensitiveToken(text: String): Boolean =
        SPLIT_NUMBER.containsMatchIn(text) || text.split(WHITESPACE).any { TextClassifier.looksSensitive(it) }

    /** A shortcut called "password" or "pin" is there to hold a secret, whatever its text is. */
    fun namesASecret(trigger: String): Boolean {
        val name = trigger.lowercase()
        return name in SECRET_NAMES || SECRET_NAME_PARTS.any { it in name }
    }

    private val WHITESPACE = Regex("\\s+")

    /** Four or more digits with only separators between them: "98 01 23 45 67", "4111-1111". */
    private val SPLIT_NUMBER = Regex("""\p{Nd}(?:[\s\-./()]*\p{Nd}){3,}""")

    private val SECRET_NAMES = setOf("pw", "pwd", "passwd", "otp", "pin", "mpin", "cvv", "cvc", "पिन", "ओटीपी")
    private val SECRET_NAME_PARTS = listOf("password", "passcode", "पासवर्ड")
}

/** Why a shortcut was not saved. Shown to the user by the settings screen. */
sealed interface ShortcutRejection {
    /** The trigger or the text is empty, too long, or the trigger has a space. */
    data class Invalid(val error: ShortcutError) : ShortcutRejection

    /** The shortcut holds an e-mail address, a link, a code-like number, or is named after a secret. */
    data object SensitiveContent : ShortcutRejection

    /** The user already has the maximum number of shortcuts. */
    data object LimitReached : ShortcutRejection
}

internal object ShortcutPolicy {
    const val MAX_SHORTCUTS = 500

    /** Null when the shortcut may be stored. [trigger] must already be normalised. */
    fun check(trigger: String, expansion: String): ShortcutRejection? {
        Shortcut.validate(trigger, expansion)?.let { return ShortcutRejection.Invalid(it) }
        val sensitive = PersistencePolicy.namesASecret(trigger) ||
            PersistencePolicy.containsSensitiveToken(trigger) ||
            PersistencePolicy.containsSensitiveToken(expansion)
        return if (sensitive) ShortcutRejection.SensitiveContent else null
    }
}
