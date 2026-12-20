package com.shuddhatype.core.voice

import android.speech.SpeechRecognizer

/**
 * The speech recogniser behind an interface, so the controller can be tested without a device.
 * All calls and callbacks happen on the main thread.
 */
interface SpeechEngine {
    fun isAvailable(): Boolean

    fun start(languageTag: String, preferOffline: Boolean, listener: Listener)

    /** Stop listening and deliver the final result. */
    fun stop()

    /** Stop listening and deliver nothing. */
    fun cancel()

    /** Release the recogniser; the engine can be started again later. */
    fun destroy()

    interface Listener {
        fun onPartial(text: String)
        fun onFinal(text: String)
        fun onError(error: VoiceError)
        fun onPermissionDenied()
    }
}

/** Maps SpeechRecognizer error codes. Null means "permission denied", handled separately. */
object RecognizerErrors {
    fun toVoiceError(code: Int): VoiceError? = when (code) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> null
        SpeechRecognizer.ERROR_NO_MATCH -> VoiceError.NO_MATCH
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceError.SPEECH_TIMEOUT
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> VoiceError.NETWORK
        SpeechRecognizer.ERROR_AUDIO -> VoiceError.AUDIO
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> VoiceError.BUSY
        SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED, SpeechRecognizer.ERROR_CLIENT -> VoiceError.SERVICE
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> VoiceError.LANGUAGE_NOT_SUPPORTED
        else -> VoiceError.UNKNOWN
    }
}
