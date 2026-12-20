package com.shuddhatype.core.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * [SpeechEngine] on top of the platform SpeechRecognizer.
 *
 * Privacy: only recognised text is read. The audio buffer callback is ignored, no audio extras
 * are requested, and nothing is written to disk, so raw audio never enters this app's memory
 * or storage.
 *
 * Holds the application context only, so it cannot leak the input method service.
 */
class AndroidSpeechEngine(context: Context) : SpeechEngine {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null

    override fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    override fun start(languageTag: String, preferOffline: Boolean, listener: SpeechEngine.Listener) {
        checkMainThread()
        val active = recognizer ?: SpeechRecognizer.createSpeechRecognizer(appContext).also { recognizer = it }
        active.setRecognitionListener(Adapter(listener))
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
        if (preferOffline) intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        active.startListening(intent)
    }

    override fun stop() {
        checkMainThread()
        recognizer?.stopListening()
    }

    override fun cancel() {
        checkMainThread()
        recognizer?.cancel()
    }

    override fun destroy() {
        checkMainThread()
        recognizer?.setRecognitionListener(null)
        recognizer?.destroy()
        recognizer = null
    }

    private fun checkMainThread() {
        check(Looper.myLooper() == Looper.getMainLooper()) { "SpeechRecognizer must be used on the main thread" }
    }

    private class Adapter(private val listener: SpeechEngine.Listener) : RecognitionListener {
        override fun onPartialResults(partialResults: Bundle?) {
            best(partialResults)?.let(listener::onPartial)
        }

        override fun onResults(results: Bundle?) {
            listener.onFinal(best(results).orEmpty())
        }

        override fun onError(error: Int) {
            val mapped = RecognizerErrors.toVoiceError(error)
            if (mapped == null) listener.onPermissionDenied() else listener.onError(mapped)
        }

        /** Raw audio is deliberately ignored: never read, logged or stored. */
        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        private fun best(bundle: Bundle?): String? =
            bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
    }
}
