package com.shuddhatype.core.voice

import android.speech.SpeechRecognizer

/** One speech recognition service of the phone that can be asked to listen. */
data class SpeechService(
    /** [DEFAULT], [ON_DEVICE], or the flattened component name of a recognition service. */
    val id: String,
    /** The name the phone shows for it, for messages. */
    val label: String = "",
) {
    companion object {
        /** The service chosen in the phone's settings. */
        const val DEFAULT = "default"

        /** The phone's offline recogniser (Android 12 and newer). */
        const val ON_DEVICE = "on-device"
    }
}

/**
 * The speech recognisers of the phone behind an interface, so the controller can be tested
 * without a device. All calls and callbacks happen on the main thread.
 */
interface SpeechEngine {
    /**
     * The services worth trying, best first; empty when the phone has none. A phone often has
     * several, and the one set as default may not know the language or may not answer at all.
     */
    fun services(preferOffline: Boolean): List<SpeechService>

    /** Starts a new recogniser on [service]; an earlier one is dropped first. */
    fun start(service: SpeechService, languageTag: String, preferOffline: Boolean, listener: Listener)

    /** Stop listening and deliver the final result. */
    fun stop()

    /** Stop listening, deliver nothing and let go of the recogniser. */
    fun cancel()

    /** Release everything; the engine can be started again later. */
    fun destroy()

    interface Listener {
        /** The service is hearing the microphone now. */
        fun onReady()

        fun onSpeechStart()

        fun onSpeechEnd()

        fun onPartial(text: String)

        fun onFinal(text: String)

        /** [code] is the SpeechRecognizer error number. */
        fun onError(code: Int)
    }
}

/** Maps SpeechRecognizer error codes. Null means "no permission", which has two causes. */
object RecognizerErrors {
    fun toVoiceError(code: Int): VoiceError? = when (code) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> null
        SpeechRecognizer.ERROR_NO_MATCH -> VoiceError.NO_MATCH
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceError.SPEECH_TIMEOUT
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> VoiceError.NETWORK
        SpeechRecognizer.ERROR_AUDIO -> VoiceError.AUDIO
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> VoiceError.BUSY
        SpeechRecognizer.ERROR_SERVER,
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
        SpeechRecognizer.ERROR_CLIENT,
        SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT,
        SpeechRecognizer.ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS,
        -> VoiceError.SERVICE
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> VoiceError.LANGUAGE_NOT_SUPPORTED
        else -> VoiceError.UNKNOWN
    }
}
