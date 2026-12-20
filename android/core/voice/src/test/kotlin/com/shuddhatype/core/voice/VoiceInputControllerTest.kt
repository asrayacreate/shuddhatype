package com.shuddhatype.core.voice

import android.text.InputType
import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.common.InputLanguage
import org.junit.Test

class VoiceInputControllerTest {

    private class FakeEngine(var available: Boolean = true) : SpeechEngine {
        val calls = mutableListOf<String>()
        var listener: SpeechEngine.Listener? = null
        var availabilityChecks = 0
        var failOnStart: RuntimeException? = null

        override fun isAvailable(): Boolean {
            availabilityChecks++
            return available
        }

        override fun start(languageTag: String, preferOffline: Boolean, listener: SpeechEngine.Listener) {
            failOnStart?.let { throw it }
            calls += "start:$languageTag:$preferOffline"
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
        override fun onCleared() { events += "cleared" }
        override fun onPermissionRequired() { events += "permission" }
    }

    private val engine = FakeEngine()
    private val sink = FakeSink()
    private var permissionGranted = true
    private var permissionChecks = 0
    private val controller = VoiceInputController(
        engine = engine,
        hasMicPermission = {
            permissionChecks++
            permissionGranted
        },
        sink = sink,
    )

    private val textField = EditorField(InputType.TYPE_CLASS_TEXT)
    private val passwordField = EditorField(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
    private val otpField = EditorField(InputType.TYPE_CLASS_NUMBER)

    private fun start(field: EditorField = textField, incognito: Boolean = false, preferOffline: Boolean = false) =
        controller.start(field, InputLanguage.NEPALI_ROMAN, preferOffline, incognito)

    @Test
    fun `password and code fields never reach the recogniser or the permission check`() {
        for (field in listOf(passwordField, otpField)) {
            start(field)
            assertThat(controller.state.value).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD))
        }
        assertThat(engine.calls).isEmpty()
        assertThat(engine.availabilityChecks).isEqualTo(0)
        assertThat(permissionChecks).isEqualTo(0)
        assertThat(sink.events).isEmpty()
    }

    @Test
    fun `incognito blocks voice on a normal field`() {
        start(incognito = true)
        assertThat(controller.state.value).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD))
        assertThat(engine.calls).isEmpty()
    }

    @Test
    fun `missing permission asks for it and keeps the recogniser closed`() {
        permissionGranted = false
        start()
        assertThat(controller.state.value).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.PERMISSION_MISSING))
        assertThat(sink.events).containsExactly("permission")
        assertThat(engine.calls).isEmpty()
    }

    @Test
    fun `missing recognition service is reported without a crash`() {
        engine.available = false
        start()
        assertThat(controller.state.value).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.NO_RECOGNIZER))
        assertThat(engine.calls).isEmpty()
        assertThat(sink.events).isEmpty()
    }

    @Test
    fun `a full dictation shows partial text then commits the final text`() {
        start(preferOffline = true)
        assertThat(engine.calls).containsExactly("start:ne-NP:true")
        assertThat(controller.state.value).isEqualTo(VoiceState.Listening("ne-NP"))

        engine.listener!!.onPartial("नमस्ते")
        assertThat(controller.state.value).isEqualTo(VoiceState.Listening("ne-NP", "नमस्ते"))

        engine.listener!!.onFinal("नमस्ते साथी")
        assertThat(controller.state.value).isEqualTo(VoiceState.Idle)
        assertThat(sink.events).containsExactly("partial:नमस्ते", "final:नमस्ते साथी").inOrder()
        assertThat(sink.lastResult!!.learnableWords).containsExactly("नमस्ते", "साथी").inOrder()
    }

    @Test
    fun `a dictated code is typed but never offered for learning`() {
        start()
        engine.listener!!.onFinal("मेरो कोड 482913")
        assertThat(sink.lastResult!!.text).isEqualTo("मेरो कोड 482913")
        assertThat(sink.lastResult!!.learnableWords).containsExactly("मेरो", "कोड").inOrder()
    }

    @Test
    fun `toggle starts when idle and finishes when listening`() {
        controller.toggle(textField, InputLanguage.ENGLISH, preferOffline = false, incognito = false)
        controller.toggle(textField, InputLanguage.ENGLISH, preferOffline = false, incognito = false)
        assertThat(engine.calls).containsExactly("start:en-US:false", "stop").inOrder()
        assertThat(controller.state.value).isEqualTo(VoiceState.Listening("en-US"))
    }

    @Test
    fun `an error is shown and the next tap retries`() {
        start()
        engine.listener!!.onPartial("नम")
        engine.listener!!.onError(VoiceError.NO_MATCH)
        assertThat(controller.state.value).isEqualTo(VoiceState.Error(VoiceError.NO_MATCH))
        assertThat(sink.events).containsExactly("partial:नम", "cleared").inOrder()

        start()
        assertThat(controller.state.value).isEqualTo(VoiceState.Listening("ne-NP"))
        assertThat(engine.calls.count { it.startsWith("start") }).isEqualTo(2)
    }

    @Test
    fun `permission revoked mid-session asks again`() {
        start()
        engine.listener!!.onPermissionDenied()
        assertThat(controller.state.value).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.PERMISSION_MISSING))
        assertThat(sink.events).containsExactly("cleared", "permission").inOrder()
    }

    @Test
    fun `callbacks arriving after cancel are ignored`() {
        start()
        val stale = engine.listener!!
        controller.cancel()
        assertThat(engine.calls).containsExactly("start:ne-NP:false", "cancel").inOrder()

        stale.onPartial("late")
        stale.onFinal("late")
        stale.onError(VoiceError.AUDIO)
        assertThat(controller.state.value).isEqualTo(VoiceState.Idle)
        assertThat(sink.events).containsExactly("cleared")
    }

    @Test
    fun `callbacks from an older session cannot affect a new one`() {
        start()
        val old = engine.listener!!
        controller.cancel()
        start()

        old.onFinal("old text")
        assertThat(controller.state.value).isEqualTo(VoiceState.Listening("ne-NP"))
        assertThat(sink.events).doesNotContain("final:old text")
    }

    @Test
    fun `moving into a password field stops the microphone immediately`() {
        start()
        engine.listener!!.onPartial("मेरो")
        controller.onFieldChanged(passwordField, incognito = false)

        assertThat(controller.state.value).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD))
        assertThat(engine.calls).containsExactly("start:ne-NP:false", "cancel").inOrder()
        assertThat(sink.events).containsExactly("partial:मेरो", "cleared").inOrder()
    }

    @Test
    fun `moving to another normal field cancels listening`() {
        start()
        controller.onFieldChanged(textField, incognito = false)
        assertThat(controller.state.value).isEqualTo(VoiceState.Idle)
        assertThat(engine.calls).contains("cancel")
    }

    @Test
    fun `a recogniser that fails to start becomes an error, not a crash`() {
        engine.failOnStart = SecurityException("no access")
        start()
        assertThat(controller.state.value).isEqualTo(VoiceState.Error(VoiceError.SERVICE))
        assertThat(sink.events).containsExactly("cleared")
    }

    @Test
    fun `release cancels, destroys the engine and ignores later use`() {
        start()
        controller.release()
        assertThat(engine.calls).containsExactly("start:ne-NP:false", "cancel", "destroy").inOrder()

        start()
        controller.release()
        assertThat(engine.calls).hasSize(3)
        assertThat(controller.state.value).isEqualTo(VoiceState.Idle)
    }
}
