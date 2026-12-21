package com.shuddhatype.core.voice

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.shuddhatype.core.common.SafeLog

/**
 * [SpeechEngine] on top of the platform SpeechRecognizer.
 *
 * Privacy: only recognised text is read. The audio buffer callback is ignored, no audio extras
 * are requested, and nothing is written to disk, so raw audio never enters this app's memory
 * or storage. Speech is only ever handed to a recognition service that is part of the phone's
 * own system software, or to the one the user chose as default in the phone's settings; never to
 * a service from some other app the user happened to install.
 *
 * Holds the application context only, so it cannot leak the input method service. A fresh
 * recogniser is made for every dictation and released when it ends: a recogniser kept open
 * keeps the speech service's process alive, and reusing one after an error is unreliable.
 */
class AndroidSpeechEngine(context: Context) : SpeechEngine {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null

    override fun services(preferOffline: Boolean): List<SpeechService> {
        val installed = appContext.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
        if (installed.isEmpty()) return emptyList()
        val chosen = defaultService()
        val result = ArrayList<SpeechService>()
        if (preferOffline && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)) {
            result += SpeechService(SpeechService.ON_DEVICE)
        }
        result += SpeechService(SpeechService.DEFAULT, installed.firstOrNull { it.component() == chosen }?.label().orEmpty())
        // The default may not know the language, or may not answer (seen on phones whose maker
        // ships its own speech engine). The phone's other built-in services are the fallback.
        installed.asSequence()
            .filter { it.isPartOfSystem() && it.component() != chosen }
            .sortedBy { FALLBACK_ORDER.indexOf(it.serviceInfo.packageName).let { index -> if (index < 0) FALLBACK_ORDER.size else index } }
            .take(MAX_FALLBACKS)
            .forEach { result += SpeechService(it.component().flattenToString(), it.label()) }
        return result
    }

    override fun start(service: SpeechService, languageTag: String, preferOffline: Boolean, listener: SpeechEngine.Listener) {
        checkMainThread()
        release()
        val created = when (service.id) {
            SpeechService.DEFAULT -> SpeechRecognizer.createSpeechRecognizer(appContext)
            SpeechService.ON_DEVICE ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
                } else {
                    SpeechRecognizer.createSpeechRecognizer(appContext)
                }
            else -> SpeechRecognizer.createSpeechRecognizer(appContext, ComponentName.unflattenFromString(service.id))
        }
        recognizer = created
        created.setRecognitionListener(Adapter(listener))
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
        if (preferOffline) intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        created.startListening(intent)
    }

    override fun stop() {
        checkMainThread()
        recognizer?.stopListening()
    }

    override fun cancel() {
        checkMainThread()
        release()
    }

    override fun destroy() {
        checkMainThread()
        release()
    }

    private fun release() {
        val old = recognizer ?: return
        recognizer = null
        try {
            old.setRecognitionListener(null)
            // destroy() also cancels a running session and unbinds the speech service.
            old.destroy()
        } catch (e: RuntimeException) {
            SafeLog.w(TAG, e) { "Releasing the speech recogniser failed" }
        }
    }

    /** The recognition service picked in the phone's settings, when the phone will say. */
    private fun defaultService(): ComponentName? = try {
        Settings.Secure.getString(appContext.contentResolver, DEFAULT_SERVICE_SETTING)?.let(ComponentName::unflattenFromString)
    } catch (e: RuntimeException) {
        null
    }

    private fun ResolveInfo.component() = ComponentName(serviceInfo.packageName, serviceInfo.name)

    private fun ResolveInfo.label(): String = try {
        loadLabel(appContext.packageManager).toString()
    } catch (e: RuntimeException) {
        ""
    }

    private fun ResolveInfo.isPartOfSystem(): Boolean =
        serviceInfo.applicationInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0

    private fun checkMainThread() {
        check(Looper.myLooper() == Looper.getMainLooper()) { "SpeechRecognizer must be used on the main thread" }
    }

    private class Adapter(private val listener: SpeechEngine.Listener) : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = listener.onReady()

        override fun onBeginningOfSpeech() = listener.onSpeechStart()

        override fun onEndOfSpeech() = listener.onSpeechEnd()

        override fun onPartialResults(partialResults: Bundle?) {
            best(partialResults)?.let(listener::onPartial)
        }

        override fun onResults(results: Bundle?) {
            listener.onFinal(best(results).orEmpty())
        }

        override fun onError(error: Int) = listener.onError(error)

        /** Raw audio is deliberately ignored: never read, logged or stored. */
        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        private fun best(bundle: Bundle?): String? =
            bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
    }

    private companion object {
        const val TAG = "SpeechEngine"

        /** Settings.Secure.VOICE_RECOGNITION_SERVICE, which is not in the public SDK. */
        const val DEFAULT_SERVICE_SETTING = "voice_recognition_service"

        const val MAX_FALLBACKS = 3

        /**
         * Built-in services tried after the default, most capable first: the Google app's
         * recogniser knows Nepali; Google's offline speech services know fewer languages.
         */
        val FALLBACK_ORDER = listOf(
            "com.google.android.googlequicksearchbox",
            "com.google.android.tts",
            "com.google.android.as",
        )
    }
}
