package com.shuddhatype.core.voice

import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.SafeLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Recognised text plus the words the keyboard is allowed to learn from it. */
data class VoiceResult(val text: String, val learnableWords: List<String>)

/** Where recognised text goes; implemented by the input method on top of InputConnection. */
interface VoiceResultSink {
    /** Show the live hypothesis as composing text. */
    fun onPartial(text: String)

    /** Commit the final text. */
    fun onFinal(result: VoiceResult)

    /** Remove any composing text left from a partial result. */
    fun onCleared()

    /** RECORD_AUDIO is missing: open the permission screen. */
    fun onPermissionRequired()
}

/**
 * Drives voice typing: checks privacy, permission and availability, runs the
 * [VoiceStateMachine] and executes its effects against the [SpeechEngine].
 *
 * Main-thread only. Create it in the service's onCreate and call [release] in onDestroy; call
 * [cancel] from onFinishInputView so the microphone never stays open after the keyboard hides.
 */
class VoiceInputController(
    private val engine: SpeechEngine,
    private val hasMicPermission: () -> Boolean,
    private val sink: VoiceResultSink,
) {
    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    val state: StateFlow<VoiceState> = _state.asStateFlow()

    /** Bumped on every start and cancel so callbacks from an older session are ignored. */
    private var session = 0
    private var preferOffline = false
    private var released = false

    /** Mic button: start when idle, finish when listening. */
    fun toggle(field: EditorField, language: InputLanguage, preferOffline: Boolean, incognito: Boolean) {
        if (_state.value is VoiceState.Listening) stop() else start(field, language, preferOffline, incognito)
    }

    fun start(field: EditorField, language: InputLanguage, preferOffline: Boolean, incognito: Boolean) {
        if (released) return
        this.preferOffline = preferOffline
        val guard = VoicePrivacyGuard.evaluate(field, incognito)
        // The recogniser and the permission are only consulted when the field allows voice.
        val allowed = guard is VoiceGuardDecision.Allowed
        dispatch(
            VoiceEvent.StartRequested(
                guard = guard,
                hasPermission = allowed && hasMicPermission(),
                recognizerAvailable = allowed && engine.isAvailable(),
                languageTag = language.languageTag,
            ),
        )
    }

    fun stop() = dispatch(VoiceEvent.StopRequested)

    fun cancel() = dispatch(VoiceEvent.CancelRequested)

    /** Call from onStartInput: listening never continues into another field. */
    fun onFieldChanged(field: EditorField, incognito: Boolean) {
        val blocked = VoicePrivacyGuard.evaluate(field, incognito) is VoiceGuardDecision.Blocked
        if (blocked && _state.value is VoiceState.Listening) dispatch(VoiceEvent.FieldBecameSensitive) else cancel()
    }

    fun release() {
        if (released) return
        cancel()
        released = true
        engine.destroy()
    }

    private fun dispatch(event: VoiceEvent) {
        if (released) return
        val transition = VoiceStateMachine.reduce(_state.value, event)
        _state.value = transition.state
        transition.effects.forEach(::run)
    }

    private fun run(effect: VoiceEffect) {
        when (effect) {
            is VoiceEffect.StartRecognizer -> startEngine(effect.languageTag)
            VoiceEffect.StopRecognizer -> engine.stop()
            VoiceEffect.CancelRecognizer -> {
                session++
                engine.cancel()
            }
            is VoiceEffect.ShowPartial -> sink.onPartial(effect.text)
            is VoiceEffect.CommitFinal -> sink.onFinal(VoiceResult(effect.text, VoicePrivacyGuard.learnableWords(effect.text)))
            VoiceEffect.ClearPartial -> sink.onCleared()
            VoiceEffect.RequestPermission -> sink.onPermissionRequired()
        }
    }

    private fun startEngine(languageTag: String) {
        val mine = ++session
        val listener = object : SpeechEngine.Listener {
            override fun onPartial(text: String) = ifCurrent { dispatch(VoiceEvent.PartialResult(text)) }
            override fun onFinal(text: String) = ifCurrent { dispatch(VoiceEvent.FinalResult(text)) }
            override fun onError(error: VoiceError) = ifCurrent { dispatch(VoiceEvent.RecognizerError(error)) }
            override fun onPermissionDenied() = ifCurrent { dispatch(VoiceEvent.PermissionLost) }

            private inline fun ifCurrent(block: () -> Unit) {
                if (mine == session) block()
            }
        }
        try {
            engine.start(languageTag, preferOffline, listener)
        } catch (e: RuntimeException) {
            // SecurityException or a dead recognition service: report, never crash the keyboard.
            SafeLog.w(TAG, e) { "Starting speech recognition failed" }
            dispatch(VoiceEvent.RecognizerError(VoiceError.SERVICE))
        }
    }

    private companion object {
        const val TAG = "VoiceInput"
    }
}
