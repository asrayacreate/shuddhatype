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

    /** The dictation ended without a final text: keep whatever is shown as ordinary text. */
    fun onPreviewEnded()

    /** RECORD_AUDIO is missing: open the permission screen. */
    fun onPermissionRequired()
}

/**
 * Drives voice typing: checks privacy, permission and availability, runs the
 * [VoiceStateMachine] and executes its effects against the [SpeechEngine].
 *
 * What a phone calls "speech recognition" varies a lot: the default service may not know
 * Nepali, may have no microphone access, or may never answer. So the controller
 *  - tries the phone's services in turn until one starts ([ServiceRanking] remembers which),
 *  - never waits for ever: every phase has a time limit ([timer]),
 *  - and ends in a state that names the problem instead of an endless "listening".
 *
 * Main-thread only. Create it in the service's onCreate and call [release] in onDestroy; call
 * [cancel] from onFinishInputView so the microphone never stays open after the keyboard hides.
 */
class VoiceInputController(
    private val engine: SpeechEngine,
    private val hasMicPermission: () -> Boolean,
    private val sink: VoiceResultSink,
    private val timer: VoiceTimer = VoiceTimer.NONE,
) {
    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    val state: StateFlow<VoiceState> = _state.asStateFlow()

    /** Bumped whenever a recogniser is started or dropped, so callbacks from an older one are ignored. */
    private var session = 0
    private var preferOffline = false
    private var released = false

    private val ranking = ServiceRanking()

    /** The services of the running dictation, best first, and the one in use. */
    private var queue: List<SpeechService> = emptyList()
    private var position = 0
    private val failures = ArrayList<Failure>()

    private var watchdog: VoiceTimer.Handle? = null
    private var watchdogId = 0

    private class Failure(val error: VoiceError, val code: String)

    /** Mic button: start when idle, finish when listening. */
    fun toggle(field: EditorField, language: InputLanguage, preferOffline: Boolean, incognito: Boolean) {
        if (_state.value is VoiceState.Listening) stop() else start(field, language, preferOffline, incognito)
    }

    fun start(field: EditorField, language: InputLanguage, preferOffline: Boolean, incognito: Boolean) {
        if (released) return
        if (_state.value is VoiceState.Listening) return
        this.preferOffline = preferOffline
        val guard = VoicePrivacyGuard.evaluate(field, incognito)
        // The recogniser and the permission are only consulted when the field allows voice.
        val allowed = guard is VoiceGuardDecision.Allowed
        val services = if (allowed) availableServices(preferOffline) else emptyList()
        queue = ranking.order(services, language.languageTag)
        position = 0
        failures.clear()
        dispatch(
            VoiceEvent.StartRequested(
                guard = guard,
                hasPermission = allowed && hasMicPermission(),
                recognizerAvailable = services.isNotEmpty(),
                languageTag = language.languageTag,
            ),
        )
    }

    /** Mic tapped while listening: ask for the text of what was heard. */
    fun stop() = dispatch(VoiceEvent.StopRequested)

    /** Stop now. Words already shown stay in the field. */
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
        try {
            engine.destroy()
        } catch (e: RuntimeException) {
            SafeLog.w(TAG, e) { "Releasing speech recognition failed" }
        }
    }

    // ---- State machine plumbing --------------------------------------------------------------

    private fun dispatch(event: VoiceEvent) {
        if (released) return
        val before = _state.value
        val transition = VoiceStateMachine.reduce(before, event)
        _state.value = transition.state
        if (before is VoiceState.Listening && transition.state !is VoiceState.Listening) dropRecognizer()
        transition.effects.forEach(::run)
        // Read the state again: an effect may have moved it on (a recogniser that failed to start).
        val now = _state.value
        if (now is VoiceState.Listening) armWatchdog(now.phase) else disarmWatchdog()
    }

    private fun run(effect: VoiceEffect) {
        when (effect) {
            is VoiceEffect.StartRecognizer -> startEngine(effect.languageTag)
            VoiceEffect.StopRecognizer ->
                try {
                    engine.stop()
                } catch (e: RuntimeException) {
                    SafeLog.w(TAG, e) { "Stopping speech recognition failed" }
                }
            is VoiceEffect.ShowPartial -> sink.onPartial(effect.text)
            is VoiceEffect.CommitFinal -> sink.onFinal(VoiceResult(effect.text, VoicePrivacyGuard.learnableWords(effect.text)))
            VoiceEffect.EndPreview -> sink.onPreviewEnded()
            VoiceEffect.RequestPermission -> sink.onPermissionRequired()
        }
    }

    /** Lets go of the recogniser in use; whatever it still sends is ignored. */
    private fun dropRecognizer() {
        session++
        try {
            engine.cancel()
        } catch (e: RuntimeException) {
            SafeLog.w(TAG, e) { "Cancelling speech recognition failed" }
        }
    }

    private fun availableServices(preferOffline: Boolean): List<SpeechService> = try {
        engine.services(preferOffline)
    } catch (e: RuntimeException) {
        SafeLog.w(TAG, e) { "Speech services could not be listed" }
        emptyList()
    }

    // ---- One recogniser ----------------------------------------------------------------------

    private fun startEngine(languageTag: String) {
        val service = queue.getOrNull(position)
        if (service == null) {
            onFailure(VoiceCodes.START_FAILED, VoiceError.SERVICE)
            return
        }
        val mine = ++session
        val listener = object : SpeechEngine.Listener {
            override fun onReady() = ifCurrent { dispatch(VoiceEvent.RecognizerReady) }

            // Some services never say "ready" but do say that speech began.
            override fun onSpeechStart() = ifCurrent { dispatch(VoiceEvent.RecognizerReady) }
            override fun onSpeechEnd() = ifCurrent { dispatch(VoiceEvent.SpeechEnded) }
            override fun onPartial(text: String) = ifCurrent { dispatch(VoiceEvent.PartialResult(text)) }
            override fun onFinal(text: String) = ifCurrent { onFinalText(text) }
            override fun onError(code: Int) = ifCurrent { onFailure(code.toString(), RecognizerErrors.toVoiceError(code)) }

            private inline fun ifCurrent(block: () -> Unit) {
                if (mine == session && !released) block()
            }
        }
        try {
            engine.start(service, languageTag, preferOffline, listener)
        } catch (e: RuntimeException) {
            // SecurityException or a dead recognition service: report, never crash the keyboard.
            SafeLog.w(TAG, e) { "Starting speech recognition failed" }
            if (mine == session) onFailure(VoiceCodes.START_FAILED, VoiceError.SERVICE)
        }
    }

    private fun onFinalText(text: String) {
        val listening = _state.value as? VoiceState.Listening ?: return
        queue.getOrNull(position)?.let { service ->
            val heard = text.isNotBlank() || listening.partialText.isNotBlank()
            if (heard) ranking.onSuccess(service, listening.languageTag) else ranking.onSoftFailure(service, listening.languageTag)
        }
        dispatch(VoiceEvent.FinalResult(text))
    }

    /**
     * The recogniser in use reported a problem, or ran out of time. [mapped] is null for the
     * "no permission" error, which has two very different causes.
     */
    private fun onFailure(code: String, mapped: VoiceError?) {
        val listening = _state.value as? VoiceState.Listening ?: return
        val error = when {
            mapped != null -> mapped
            // This app has the permission, so it is the phone's speech service that lacks it.
            hasMicPermission() -> VoiceError.SERVICE_PERMISSION
            else -> {
                dispatch(VoiceEvent.PermissionLost)
                return
            }
        }
        val service = queue.getOrNull(position)
        val languageTag = listening.languageTag
        if (listening.partialText.isNotBlank()) {
            // Words were heard and shown; the service works, whatever went wrong afterwards.
            service?.let { ranking.onSuccess(it, languageTag) }
            dispatch(VoiceEvent.RecognizerError(error, code))
            return
        }
        failures += Failure(error, code)
        val early = listening.phase == VoicePhase.STARTING
        if (service != null) {
            if (isHard(error, early)) ranking.onHardFailure(service, languageTag) else if (!early) ranking.onSoftFailure(service, languageTag)
        }
        // Another service is only tried while the user has not been heard by this one.
        val mayMoveOn = early || error in ALWAYS_MOVE_ON
        if (mayMoveOn && position + 1 < queue.size) {
            position++
            dropRecognizer()
            dispatch(VoiceEvent.ServiceSwitched)
            startEngine(languageTag)
        } else {
            val shown = failures.minBy { PRIORITY.indexOf(it.error).let { index -> if (index < 0) PRIORITY.size else index } }
            dispatch(VoiceEvent.RecognizerError(shown.error, failures.joinToString("-") { it.code }))
        }
    }

    /** A failure that says the service cannot do this job at all, not just this once. */
    private fun isHard(error: VoiceError, early: Boolean): Boolean = when (error) {
        VoiceError.LANGUAGE_NOT_SUPPORTED, VoiceError.SERVICE_PERMISSION -> true
        VoiceError.NO_RESPONSE -> early
        else -> false
    }

    // ---- Time limits -------------------------------------------------------------------------

    private fun armWatchdog(phase: VoicePhase) {
        disarmWatchdog()
        val id = watchdogId
        val limit = when (phase) {
            VoicePhase.STARTING -> START_TIMEOUT_MILLIS
            VoicePhase.LISTENING -> SILENCE_TIMEOUT_MILLIS
            VoicePhase.FINISHING -> FINISH_TIMEOUT_MILLIS
        }
        watchdog = timer.schedule(limit) { if (id == watchdogId && !released) onTimeLimit() }
    }

    private fun disarmWatchdog() {
        watchdogId++
        watchdog?.cancel()
        watchdog = null
    }

    private fun onTimeLimit() {
        val listening = _state.value as? VoiceState.Listening ?: return
        when (listening.phase) {
            VoicePhase.STARTING -> onFailure(VoiceCodes.START_TIMEOUT, VoiceError.NO_RESPONSE)
            // A long silence: ask for the text of whatever was heard.
            VoicePhase.LISTENING -> dispatch(VoiceEvent.StopRequested)
            VoicePhase.FINISHING -> onFailure(VoiceCodes.FINISH_TIMEOUT, VoiceError.NO_RESPONSE)
        }
    }

    companion object {
        private const val TAG = "VoiceInput"

        /** A working service answers "ready" well within this; a dead one never does. */
        const val START_TIMEOUT_MILLIS = 6_000L

        /** Nothing at all from the service for this long while listening. */
        const val SILENCE_TIMEOUT_MILLIS = 30_000L

        /** After speaking ends, the text must arrive within this. */
        const val FINISH_TIMEOUT_MILLIS = 8_000L

        /** Problems that another service may not have, even after this one began listening. */
        private val ALWAYS_MOVE_ON = setOf(VoiceError.LANGUAGE_NOT_SUPPORTED, VoiceError.SERVICE_PERMISSION)

        /** When several services failed, the problem the user can do most about is shown. */
        private val PRIORITY = listOf(
            VoiceError.NETWORK,
            VoiceError.SERVICE_PERMISSION,
            VoiceError.LANGUAGE_NOT_SUPPORTED,
            VoiceError.AUDIO,
            VoiceError.BUSY,
            VoiceError.NO_RESPONSE,
            VoiceError.SERVICE,
        )
    }
}
