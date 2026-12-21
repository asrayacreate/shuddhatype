package com.shuddhatype.data.storage

import com.shuddhatype.core.suggest.LearningEvent
import com.shuddhatype.core.suggest.LearningFilter
import com.shuddhatype.core.suggest.Shortcut
import com.shuddhatype.core.suggest.ShortcutError

/**
 * The single place that decides what may be written to disk.
 *
 * Auto-learning is strict: the keyboard already filters what it learns, and this is the second
 * check at the storage door, so a mistake elsewhere still cannot put a code, an e-mail address
 * or a link into the learned-word file. Shortcuts follow their own, looser rule: see
 * [ShortcutPolicy].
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

    /** A shortcut called "password", "pw", "otp" or "pin" is there to hold a secret, whatever its text is. */
    fun namesASecret(trigger: String): Boolean {
        val name = trigger.lowercase()
        return name in SECRET_NAMES || SECRET_NAME_PARTS.any { it in name }
    }

    /** The whole name is a word for a secret: "password", "pw", "otp", "pin". For names that may be phrases. */
    fun isSecretName(name: String): Boolean {
        val lower = name.trim().lowercase()
        return lower in SECRET_NAMES || lower in SECRET_NAME_PARTS
    }

    /** True when [text] holds a secret with its label: "password: …", "PIN = …". For long texts. */
    fun holdsLabelledValue(text: String): Boolean = SECRET_LABEL_WITH_VALUE.containsMatchIn(text.lowercase())

    /**
     * True when [text] is plainly a labelled secret: a word such as "password", "OTP" or "PIN"
     * followed by ":" or "=", or standing next to a code-like number ("OTP 482913", "pin 1234").
     * A password without such a label cannot be recognised; no rule can.
     */
    fun isLabelledSecret(text: String): Boolean {
        val lower = text.lowercase()
        if (!SECRET_LABEL.containsMatchIn(lower)) return false
        return SECRET_LABEL_WITH_VALUE.containsMatchIn(lower) || CODE_NUMBER.containsMatchIn(text)
    }

    /** Four or more digits with only separators between them: "482913", "98 01 23", "4111-1111". */
    private val CODE_NUMBER = Regex("""\p{Nd}(?:[\s\-./()]*\p{Nd}){3,}""")

    private val SECRET_NAMES = setOf("pw", "pwd", "passwd", "otp", "pin", "mpin", "cvv", "cvc", "पिन", "ओटीपी")
    private val SECRET_NAME_PARTS = listOf("password", "passcode", "पासवर्ड")

    private const val LABEL = """(?<![\p{L}\p{M}])(?:password|passcode|passwd|pwd|pw|otp|pin|mpin|cvv|cvc|पासवर्ड|पिन|ओटीपी)(?![\p{L}\p{M}])"""
    private val SECRET_LABEL = Regex(LABEL)
    private val SECRET_LABEL_WITH_VALUE = Regex("""$LABEL\s*[:=]""")
}

/** Why a shortcut was not saved. Shown to the user by the settings screen. */
sealed interface ShortcutRejection {
    /** The trigger or the text is empty, too long, or the trigger has a space. */
    data class Invalid(val error: ShortcutError) : ShortcutRejection

    /** The shortcut is named after a secret ("pw", "otp", "pin") or its text is a labelled secret. */
    data object SensitiveContent : ShortcutRejection

    /** The user already has the maximum number of shortcuts. */
    data object LimitReached : ShortcutRejection
}

internal object ShortcutPolicy {
    const val MAX_SHORTCUTS = 500

    /**
     * Null when the shortcut may be stored. [trigger] must already be normalised.
     *
     * A shortcut is text the user saves on purpose, so practical details are allowed: an e-mail
     * address, a phone number, a postal code, a date, a time, a link. This is deliberately
     * looser than auto-learning, which never keeps any of these. Only shortcuts that are
     * plainly there to hold a password, OTP or PIN are refused.
     */
    fun check(trigger: String, expansion: String): ShortcutRejection? {
        Shortcut.validate(trigger, expansion)?.let { return ShortcutRejection.Invalid(it) }
        val sensitive = PersistencePolicy.namesASecret(trigger) || PersistencePolicy.isLabelledSecret(expansion)
        return if (sensitive) ShortcutRejection.SensitiveContent else null
    }
}
