package com.shuddhatype.core.voice

/** What the voice button should show. Exactly one state is current at any time. */
sealed interface VoiceState {
    data object Idle : VoiceState

    /**
     * A dictation is running. [phase] says whether the phone's speech service is really hearing
     * the user yet; [partialText] is the live hypothesis shown as composing text.
     */
    data class Listening(
        val languageTag: String,
        val partialText: String = "",
        val phase: VoicePhase = VoicePhase.STARTING,
    ) : VoiceState

    /**
     * Recognition ended with a problem. [code] is a short technical code to quote when asking
     * for help: the speech service's own error numbers, or one of [VoiceCodes].
     */
    data class Error(val error: VoiceError, val code: String = "") : VoiceState

    /** Voice typing cannot start here at all. */
    data class Unavailable(val reason: VoiceUnavailableReason) : VoiceState
}

enum class VoicePhase {
    /** The speech service has been asked to listen but has not answered yet. */
    STARTING,

    /** The speech service says it is hearing the microphone. */
    LISTENING,

    /** Speaking is over; waiting for the final text. */
    FINISHING,
}

enum class VoiceError(val retryable: Boolean) {
    NO_MATCH(true),
    SPEECH_TIMEOUT(true),
    NETWORK(true),
    AUDIO(true),
    BUSY(true),
    SERVICE(true),
    LANGUAGE_NOT_SUPPORTED(false),

    /** The speech service never answered, or never sent the final text. */
    NO_RESPONSE(true),

    /** This app may use the microphone, but the phone's speech service may not. */
    SERVICE_PERMISSION(false),
    UNKNOWN(true),
}

/** Codes this app adds to the speech service's own error numbers. */
object VoiceCodes {
    /** The speech service did not answer after being asked to listen. */
    const val START_TIMEOUT = "T1"

    /** The speech service heard the user but never sent the text. */
    const val FINISH_TIMEOUT = "T2"

    /** The speech service could not be started at all. */
    const val START_FAILED = "X"

    /** The speech service finished normally with no text. */
    const val EMPTY_RESULT = "R0"
}

enum class VoiceUnavailableReason {
    /** Password, PIN, one-time-code, numeric or incognito field. */
    SENSITIVE_FIELD,

    /** RECORD_AUDIO has not been granted. */
    PERMISSION_MISSING,

    /** The device has no speech recognition service. */
    NO_RECOGNIZER,
}
