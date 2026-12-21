package com.shuddhatype.core.voice

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.shuddhatype.core.common.TextClassifier

/** The parts of EditorInfo the guard needs; a plain value so the rules are unit-testable. */
data class EditorField(
    val inputType: Int,
    val imeOptions: Int = 0,
    val hintText: CharSequence? = null,
)

enum class VoiceBlockReason {
    PASSWORD_FIELD,

    /** Number, phone and date fields: where PINs and one-time codes are typed. */
    NUMERIC_FIELD,

    /** The app asked for no personalised learning (private/incognito tab), or incognito is on. */
    INCOGNITO,

    /** The field's hint mentions a password, PIN, OTP, CVV or similar. */
    SENSITIVE_HINT,
}

sealed interface VoiceGuardDecision {
    data object Allowed : VoiceGuardDecision
    data class Blocked(val reason: VoiceBlockReason) : VoiceGuardDecision
}

/**
 * Decides whether the microphone may be used for the focused field. Strict on purpose: speech is
 * processed by the system recognition service, so anything secret must never be dictated.
 * The check runs before the recogniser is touched; a blocked field never opens the microphone.
 */
object VoicePrivacyGuard {

    fun evaluate(field: EditorField, incognito: Boolean = false): VoiceGuardDecision {
        val inputClass = field.inputType and InputType.TYPE_MASK_CLASS
        val variation = field.inputType and InputType.TYPE_MASK_VARIATION

        if (inputClass == InputType.TYPE_CLASS_TEXT && variation in TEXT_PASSWORD_VARIATIONS) {
            return VoiceGuardDecision.Blocked(VoiceBlockReason.PASSWORD_FIELD)
        }
        if (inputClass == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD) {
            return VoiceGuardDecision.Blocked(VoiceBlockReason.PASSWORD_FIELD)
        }
        if (inputClass == InputType.TYPE_CLASS_NUMBER ||
            inputClass == InputType.TYPE_CLASS_PHONE ||
            inputClass == InputType.TYPE_CLASS_DATETIME
        ) {
            return VoiceGuardDecision.Blocked(VoiceBlockReason.NUMERIC_FIELD)
        }
        if (incognito || field.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0) {
            return VoiceGuardDecision.Blocked(VoiceBlockReason.INCOGNITO)
        }
        if (hintLooksSensitive(field.hintText)) {
            return VoiceGuardDecision.Blocked(VoiceBlockReason.SENSITIVE_HINT)
        }
        return VoiceGuardDecision.Allowed
    }

    /**
     * Words of a dictated sentence that may be learned or kept in history. Anything that looks
     * like a code, number, e-mail address or link is dropped: it is typed into the field the
     * user chose, but never remembered by the keyboard.
     */
    fun learnableWords(dictated: CharSequence): List<String> =
        dictated.split(WHITESPACE)
            .map { it.trim(*PUNCTUATION) }
            .filter { it.isNotEmpty() && !TextClassifier.looksSensitive(it) }

    private fun hintLooksSensitive(hint: CharSequence?): Boolean {
        if (hint.isNullOrBlank()) return false
        val text = hint.toString().lowercase()
        return SENSITIVE_HINT_PHRASES.any { it in text } || SENSITIVE_HINT_WORDS.containsMatchIn(text)
    }

    private val TEXT_PASSWORD_VARIATIONS = setOf(
        InputType.TYPE_TEXT_VARIATION_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
    )

    private val SENSITIVE_HINT_PHRASES = listOf(
        "password", "passcode", "passphrase", "one-time", "one time", "verification code",
        "security code", "पासवर्ड", "ओटीपी", "गोप्य",
    )

    /** Short words matched whole, so "shipping" or "Pinterest" do not count as "pin". */
    private val SENSITIVE_HINT_WORDS = Regex("""(?<![\p{L}])(pin|otp|cvv|cvc|mpin|upi|पिन)(?![\p{L}])""")

    private val WHITESPACE = Regex("\\s+")
    private val PUNCTUATION = charArrayOf('.', ',', '!', '?', '।', ';', ':', '"', '\'', '(', ')')
}
