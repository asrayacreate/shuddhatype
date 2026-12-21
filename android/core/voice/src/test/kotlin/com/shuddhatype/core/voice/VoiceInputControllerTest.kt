package com.shuddhatype.core.voice

import android.speech.SpeechRecognizer
import android.text.InputType
import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.common.InputLanguage
import org.junit.Test

class VoiceInputControllerTest {

    private class FakeEngine : SpeechEngine {
        var services = listOf(DEFAULT)
        val calls = mutableListOf<String>()
        var listener: SpeechEngine.Listener? = null
        var serviceQueries = 0

        /** Ids of services that throw when started. */
        var broken = emptySet<String>()

        override fun services(preferOffline: Boolean): List<SpeechService> {
            serviceQueries++
            return services
        }

        override fun start(service: SpeechService, languageTag: String, preferOffline: Boolean, listener: SpeechEngine.Listener) {
            if (service.id in broken) throw SecurityException("no access")
            calls += "start:${service.id}:$languageTag:$preferOffline"
            this.listener = listener
        }

        override fun stop() { calls += "stop" }
        override fun cancel() { calls += "cancel" }
        override fun destroy() { calls += "destroy" }
    }

    private class FakeSink : VoiceResultSink {
        val events = mutableListOf<String>()
        var lastResult: VoiceResult? = null

        override fun onPartial(text: String) { events += "partial:$text" }
        override fun onFinal(result: VoiceResult) {
            events += "final:${result.text}"
            lastResult = result
        }
        override fun onPreviewEnded() { events += "ended" }
        override fun onPermissionRequired() { events += "permission" }
    }

    /** Time limits fire only when a test says so. */
    private class FakeTimer : VoiceTimer {
        class Task(val delayMillis: Long, val action: () -> Unit) {
            var done = false
        }

        private val tasks = ArrayList<Task>()

        /** The one time limit that is running, if any. */
        val pending: Task? get() = tasks.lastOrNull { !it.done }

        override fun schedule(delayMillis: Long, action: () -> Unit): VoiceTimer.Handle {
            val task = Task(delayMillis, action)
            tasks += task
            return VoiceTimer.Handle { task.done = true }
        }

        fun fire() {
            val task = pending ?: error("no time limit is running")
            task.done = true
            task.action()
        }
    }

    private val engine = FakeEngine()
    private val sink = FakeSink()
    private val timer = FakeTimer()
    private var permissionGranted = true
    private var permissionChecks = 0
    private val controller = VoiceInputController(
        engine = engine,
        hasMicPermission = {
            permissionChecks++
            permissionGranted
        },
        sink = sink,
        timer = timer,
    )

    private val textField = EditorField(InputType.TYPE_CLASS_TEXT)
    private val passwordField = EditorField(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
    private val otpField = EditorField(InputType.TYPE_CLASS_NUMBER)

    private val state: VoiceState get() = controller.state.value
    private val heard: SpeechEngine.Listener get() = engine.listener!!

    private fun start(field: EditorField = textField, incognito: Boolean = false, preferOffline: Boolean = false) =
        controller.start(field, InputLanguage.NEPALI_ROMAN, preferOffline, incognito)

    private fun listening(partial: String = "", phase: VoicePhase = VoicePhase.LISTENING) = VoiceState.Listening("ne-NP", partial, phase)

    // ---- Privacy, permission, availability ----------------------------------------------------

    @Test
    fun `password and code fields never reach the recogniser or the permission check`() {
        for (field in listOf(passwordField, otpField)) {
            start(field)
            assertThat(state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD))
        }
        assertThat(engine.calls).isEmpty()
        assertThat(engine.serviceQueries).isEqualTo(0)
        assertThat(permissionChecks).isEqualTo(0)
        assertThat(sink.events).isEmpty()
        assertThat(timer.pending).isNull()
    }

    @Test
    fun `incognito blocks voice on a normal field`() {
        start(incognito = true)
        assertThat(state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD))
        assertThat(engine.calls).isEmpty()
    }

    @Test
    fun `missing permission asks for it and keeps the recogniser closed`() {
        permissionGranted = false
        start()
        assertThat(state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.PERMISSION_MISSING))
        assertThat(sink.events).containsExactly("permission")
        assertThat(engine.calls).isEmpty()
    }

    @Test
    fun `a phone without any speech service is reported without a crash`() {
        engine.services = emptyList()
        start()
        assertThat(state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.NO_RECOGNIZER))
        assertThat(engine.calls).isEmpty()
        assertThat(sink.events).isEmpty()
    }

    // ---- A dictation that works ---------------------------------------------------------------

    @Test
    fun `a full dictation goes from starting to hearing to text and lets go of the microphone`() {
        start(preferOffline = true)
        assertThat(engine.calls).containsExactly("start:default:ne-NP:true")
        // Nothing is promised to the user before the service says it is hearing.
        assertThat(state).isEqualTo(listening(phase = VoicePhase.STARTING))

        heard.onReady()
        assertThat(state).isEqualTo(listening())

        heard.onSpeechStart()
        heard.onPartial("नमस्ते")
        assertThat(state).isEqualTo(listening("नमस्ते"))

        heard.onSpeechEnd()
        assertThat(state).isEqualTo(listening("नमस्ते", VoicePhase.FINISHING))

        heard.onFinal("नमस्ते साथी")
        assertThat(state).isEqualTo(VoiceState.Idle)
        assertThat(sink.events).containsExactly("partial:नमस्ते", "final:नमस्ते साथी").inOrder()
        assertThat(sink.lastResult!!.learnableWords).containsExactly("नमस्ते", "साथी").inOrder()
        assertThat(engine.calls).containsExactly("start:default:ne-NP:true", "cancel").inOrder()
        assertThat(timer.pending).isNull()
    }

    @Test
    fun `a service that only says speech began is still treated as hearing`() {
        start()
        heard.onSpeechStart()
        assertThat(state).isEqualTo(listening())
    }

    @Test
    fun `a dictated code is typed but never offered for learning`() {
        start()
        heard.onFinal("मेरो कोड 482913")
        assertThat(sink.lastResult!!.text).isEqualTo("मेरो कोड 482913")
        assertThat(sink.lastResult!!.learnableWords).containsExactly("मेरो", "कोड").inOrder()
    }

    @Test
    fun `the mic button starts, then asks for the text of what was heard`() {
        controller.toggle(textField, InputLanguage.ENGLISH, preferOffline = false, incognito = false)
        heard.onReady()
        controller.toggle(textField, InputLanguage.ENGLISH, preferOffline = false, incognito = false)
        assertThat(engine.calls).containsExactly("start:default:en-US:false", "stop").inOrder()
        assertThat(state).isEqualTo(VoiceState.Listening("en-US", phase = VoicePhase.FINISHING))
    }

    @Test
    fun `the mic button tapped again before the service is ready simply stops`() {
        controller.toggle(textField, InputLanguage.ENGLISH, preferOffline = false, incognito = false)
        controller.toggle(textField, InputLanguage.ENGLISH, preferOffline = false, incognito = false)
        assertThat(state).isEqualTo(VoiceState.Idle)
        assertThat(engine.calls).containsExactly("start:default:en-US:false", "cancel").inOrder()
        assertThat(timer.pending).isNull()
    }

    // ---- Problems after the service began hearing ---------------------------------------------

    @Test
    fun `words already shown stay when the service fails afterwards`() {
        start()
        heard.onReady()
        heard.onPartial("नमस्ते सबैलाई")
        heard.onError(SpeechRecognizer.ERROR_NETWORK)
        assertThat(state).isEqualTo(VoiceState.Idle)
        assertThat(sink.events).containsExactly("partial:नमस्ते सबैलाई", "ended").inOrder()
    }

    @Test
    fun `hearing nothing is reported with the service's code and the next tap retries`() {
        start()
        heard.onReady()
        heard.onError(SpeechRecognizer.ERROR_NO_MATCH)
        assertThat(state).isEqualTo(VoiceState.Error(VoiceError.NO_MATCH, "7"))
        assertThat(sink.events).containsExactly("ended")
        assertThat(timer.pending).isNull()

        start()
        assertThat(state).isEqualTo(listening(phase = VoicePhase.STARTING))
        assertThat(engine.calls.count { it.startsWith("start") }).isEqualTo(2)
    }

    @Test
    fun `an empty result with nothing shown says that nothing was heard`() {
        start()
        heard.onReady()
        heard.onFinal("")
        assertThat(state).isEqualTo(VoiceState.Error(VoiceError.NO_MATCH, VoiceCodes.EMPTY_RESULT))
    }

    @Test
    fun `an empty result keeps the words that were shown`() {
        start()
        heard.onPartial("नमस्ते")
        heard.onFinal("")
        assertThat(state).isEqualTo(VoiceState.Idle)
        assertThat(sink.events).containsExactly("partial:नमस्ते", "ended").inOrder()
    }

    @Test
    fun `losing this app's own permission mid-dictation asks for it again`() {
        start()
        permissionGranted = false
        heard.onError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        assertThat(state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.PERMISSION_MISSING))
        assertThat(sink.events).containsExactly("ended", "permission").inOrder()
    }

    @Test
    fun `a speech service without microphone access is named, and no permission screen is opened`() {
        // This app has the permission; the phone's speech service does not.
        start()
        heard.onError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        assertThat(state).isEqualTo(VoiceState.Error(VoiceError.SERVICE_PERMISSION, "9"))
        assertThat(sink.events).containsExactly("ended")
    }

    // ---- More than one speech service ---------------------------------------------------------

    @Test
    fun `when the default service does not know the language the next one is tried at once`() {
        engine.services = listOf(DEFAULT, GOOGLE)
        start()
        val first = heard
        first.onError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)

        assertThat(engine.calls).containsExactly("start:default:ne-NP:false", "cancel", "start:$GOOGLE_ID:ne-NP:false").inOrder()
        assertThat(state).isEqualTo(listening(phase = VoicePhase.STARTING))
        assertThat(sink.events).isEmpty()

        // Whatever the first service still sends is ignored.
        first.onFinal("stale")
        heard.onReady()
        heard.onFinal("नमस्ते")
        assertThat(state).isEqualTo(VoiceState.Idle)
        assertThat(sink.events).containsExactly("final:नमस्ते")

        // The next dictation goes straight to the service that worked.
        start()
        assertThat(engine.calls.last()).isEqualTo("start:$GOOGLE_ID:ne-NP:false")
    }

    @Test
    fun `a service that never answers is given up on and the next one is tried`() {
        engine.services = listOf(DEFAULT, GOOGLE)
        start()
        assertThat(timer.pending!!.delayMillis).isEqualTo(VoiceInputController.START_TIMEOUT_MILLIS)
        timer.fire()

        assertThat(engine.calls).containsExactly("start:default:ne-NP:false", "cancel", "start:$GOOGLE_ID:ne-NP:false").inOrder()
        assertThat(state).isEqualTo(listening(phase = VoicePhase.STARTING))
        heard.onReady()
        heard.onFinal("नमस्ते")
        assertThat(sink.events).containsExactly("final:नमस्ते")
    }

    @Test
    fun `when no service answers the dictation ends with a clear error instead of listening for ever`() {
        engine.services = listOf(DEFAULT, GOOGLE)
        start()
        timer.fire()
        timer.fire()
        assertThat(state).isEqualTo(VoiceState.Error(VoiceError.NO_RESPONSE, "T1-T1"))
        assertThat(engine.calls.last()).isEqualTo("cancel")
        assertThat(timer.pending).isNull()
    }

    @Test
    fun `when every service fails the problem the user can fix is the one shown`() {
        engine.services = listOf(DEFAULT, GOOGLE)
        start()
        heard.onError(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)
        heard.onError(SpeechRecognizer.ERROR_NETWORK)
        assertThat(state).isEqualTo(VoiceState.Error(VoiceError.NETWORK, "13-2"))
    }

    @Test
    fun `a service that throws when started is skipped`() {
        engine.services = listOf(DEFAULT, GOOGLE)
        engine.broken = setOf(SpeechService.DEFAULT)
        start()
        assertThat(engine.calls).containsExactly("cancel", "start:$GOOGLE_ID:ne-NP:false").inOrder()
        assertThat(state).isEqualTo(listening(phase = VoicePhase.STARTING))
    }

    @Test
    fun `a recogniser that fails to start becomes an error, not a crash`() {
        engine.broken = setOf(SpeechService.DEFAULT)
        start()
        assertThat(state).isEqualTo(VoiceState.Error(VoiceError.SERVICE, VoiceCodes.START_FAILED))
        assertThat(sink.events).containsExactly("ended")
        assertThat(timer.pending).isNull()
    }

    @Test
    fun `once a service is hearing, hearing nothing does not jump to another service`() {
        engine.services = listOf(DEFAULT, GOOGLE)
        start()
        heard.onReady()
        heard.onError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        assertThat(state).isEqualTo(VoiceState.Error(VoiceError.SPEECH_TIMEOUT, "6"))
        assertThat(engine.calls.count { it.startsWith("start") }).isEqualTo(1)
    }

    @Test
    fun `a service that hears nothing twice in a row lets another one go first`() {
        engine.services = listOf(DEFAULT, GOOGLE)
        repeat(2) {
            start()
            assertThat(engine.calls.last()).isEqualTo("start:default:ne-NP:false")
            heard.onReady()
            heard.onError(SpeechRecognizer.ERROR_NO_MATCH)
        }
        start()
        assertThat(engine.calls.last()).isEqualTo("start:$GOOGLE_ID:ne-NP:false")
    }

    // ---- Time limits --------------------------------------------------------------------------

    @Test
    fun `a long silence asks the service for whatever it heard`() {
        start()
        heard.onReady()
        assertThat(timer.pending!!.delayMillis).isEqualTo(VoiceInputController.SILENCE_TIMEOUT_MILLIS)
        timer.fire()
        assertThat(engine.calls.last()).isEqualTo("stop")
        assertThat(state).isEqualTo(listening(phase = VoicePhase.FINISHING))
        assertThat(timer.pending!!.delayMillis).isEqualTo(VoiceInputController.FINISH_TIMEOUT_MILLIS)
    }

    @Test
    fun `text that never arrives after speaking ends in an error`() {
        start()
        heard.onReady()
        heard.onSpeechEnd()
        timer.fire()
        assertThat(state).isEqualTo(VoiceState.Error(VoiceError.NO_RESPONSE, VoiceCodes.FINISH_TIMEOUT))
    }

    @Test
    fun `text that never arrives after speaking still keeps the words that were shown`() {
        start()
        heard.onPartial("नमस्ते")
        heard.onSpeechEnd()
        timer.fire()
        assertThat(state).isEqualTo(VoiceState.Idle)
        assertThat(sink.events).containsExactly("partial:नमस्ते", "ended").inOrder()
    }

    @Test
    fun `every sign of life from the service restarts the time limit`() {
        start()
        val first = timer.pending
        heard.onReady()
        val second = timer.pending
        heard.onPartial("न")
        assertThat(first!!.done).isTrue()
        assertThat(second!!.done).isTrue()
        assertThat(timer.pending).isNotNull()
    }

    // ---- Stale callbacks, field changes, release ----------------------------------------------

    @Test
    fun `callbacks arriving after cancel are ignored`() {
        start()
        val stale = heard
        controller.cancel()
        assertThat(engine.calls).containsExactly("start:default:ne-NP:false", "cancel").inOrder()

        stale.onReady()
        stale.onPartial("late")
        stale.onFinal("late")
        stale.onError(SpeechRecognizer.ERROR_AUDIO)
        assertThat(state).isEqualTo(VoiceState.Idle)
        assertThat(sink.events).containsExactly("ended")
        assertThat(timer.pending).isNull()
    }

    @Test
    fun `callbacks from an older session cannot affect a new one`() {
        start()
        val old = heard
        controller.cancel()
        start()

        old.onFinal("old text")
        assertThat(state).isEqualTo(listening(phase = VoicePhase.STARTING))
        assertThat(sink.events).doesNotContain("final:old text")
    }

    @Test
    fun `moving into a password field stops the microphone immediately`() {
        start()
        heard.onPartial("मेरो")
        controller.onFieldChanged(passwordField, incognito = false)

        assertThat(state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD))
        assertThat(engine.calls).containsExactly("start:default:ne-NP:false", "cancel").inOrder()
        assertThat(sink.events).containsExactly("partial:मेरो", "ended").inOrder()
    }

    @Test
    fun `moving to another normal field cancels listening`() {
        start()
        controller.onFieldChanged(textField, incognito = false)
        assertThat(state).isEqualTo(VoiceState.Idle)
        assertThat(engine.calls).contains("cancel")
    }

    @Test
    fun `release cancels, destroys the engine and ignores later use`() {
        start()
        controller.release()
        assertThat(engine.calls).containsExactly("start:default:ne-NP:false", "cancel", "destroy").inOrder()

        start()
        controller.release()
        assertThat(engine.calls).hasSize(3)
        assertThat(timer.pending).isNull()
    }

    private companion object {
        const val GOOGLE_ID = "com.google.android.googlequicksearchbox/.Recognizer"
        val DEFAULT = SpeechService(SpeechService.DEFAULT)
        val GOOGLE = SpeechService(GOOGLE_ID, "Google")
    }
}
