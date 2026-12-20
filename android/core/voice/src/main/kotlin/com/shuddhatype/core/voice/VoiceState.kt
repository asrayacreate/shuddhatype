package com.shuddhatype.core.voice

/** What the voice button should show. Exactly one state is current at any time. */
sealed interface VoiceState {
    data object Idle : VoiceState

    /** The recogniser is running; [partialText] is the live hypothesis shown as composing text. */
    data class Listening(val languageTag: String, val partialText: String = "") : VoiceState

    /** Recognition ended with a problem. Tapping the mic again retries when [VoiceError.retryable]. */
    data class Error(val error: VoiceError) : VoiceState

    /** Voice typing cannot start here at all. */
    data class Unavailable(val reason: VoiceUnavailableReason) : VoiceState
}

enum class VoiceError(val retryable: Boolean) {
    NO_MATCH(true),
    SPEECH_TIMEOUT(true),
    NETWORK(true),
    AUDIO(true),
    BUSY(true),
    SERVICE(true),
    LANGUAGE_NOT_SUPPORTED(false),
    UNKNOWN(true),
}

enum class VoiceUnavailableReason {
    /** Password, PIN, one-time-code, numeric or incognito field. */
    SENSITIVE_FIELD,

    /** RECORD_AUDIO has not been granted. */
    PERMISSION_MISSING,

    /** The device has no speech recognition service. */
    NO_RECOGNIZER,
}
