package com.shuddhatype.core.voice

/** Something that happened: a user action or a recogniser callback. */
sealed interface VoiceEvent {
    /** The mic button was tapped while not listening. All three checks are done by the caller. */
    data class StartRequested(
        val guard: VoiceGuardDecision,
        val hasPermission: Boolean,
        val recognizerAvailable: Boolean,
        val languageTag: String,
    ) : VoiceEvent

    /** The speech service is hearing the microphone now. */
    data object RecognizerReady : VoiceEvent

    /** The speech service decided the user has stopped speaking. */
    data object SpeechEnded : VoiceEvent

    /** The speech service in use could not do the job; another one is being started. */
    data object ServiceSwitched : VoiceEvent

    data class PartialResult(val text: String) : VoiceEvent
    data class FinalResult(val text: String) : VoiceEvent
    data class RecognizerError(val error: VoiceError, val code: String = "") : VoiceEvent

    /** The recogniser reported that RECORD_AUDIO is missing (it can be revoked at any time). */
    data object PermissionLost : VoiceEvent

    /** The mic button was tapped while listening: finish and deliver what was heard. */
    data object StopRequested : VoiceEvent

    /** Keyboard hidden, field changed or a key pressed: stop here. */
    data object CancelRequested : VoiceEvent

    /** Focus moved to a field where voice is not allowed. */
    data object FieldBecameSensitive : VoiceEvent
}

/** What the controller must do as a result of a transition. */
sealed interface VoiceEffect {
    data class StartRecognizer(val languageTag: String) : VoiceEffect

    /** Ask the recogniser for the final text of what it has heard so far. */
    data object StopRecognizer : VoiceEffect
    data class ShowPartial(val text: String) : VoiceEffect
    data class CommitFinal(val text: String) : VoiceEffect

    /** The dictation is over without a final text: what is shown stays as ordinary text. */
    data object EndPreview : VoiceEffect
    data object RequestPermission : VoiceEffect
}

data class VoiceTransition(val state: VoiceState, val effects: List<VoiceEffect> = emptyList())

/**
 * The whole voice-typing behaviour as a pure function: (state, event) -> (state, effects).
 * No Android types, no threads; the controller executes the effects on the main thread and lets
 * go of the recogniser whenever the state stops being [VoiceState.Listening].
 *
 * Two rules protect what the user said: words already shown are never taken back, and late
 * recogniser callbacks are ignored because results are only accepted while listening.
 */
object VoiceStateMachine {

    fun reduce(state: VoiceState, event: VoiceEvent): VoiceTransition = when (event) {
        is VoiceEvent.StartRequested -> start(state, event)

        VoiceEvent.RecognizerReady ->
            if (state is VoiceState.Listening && state.phase == VoicePhase.STARTING) {
                VoiceTransition(state.copy(phase = VoicePhase.LISTENING))
            } else {
                VoiceTransition(state)
            }

        VoiceEvent.SpeechEnded ->
            if (state is VoiceState.Listening) VoiceTransition(state.copy(phase = VoicePhase.FINISHING)) else VoiceTransition(state)

        VoiceEvent.ServiceSwitched ->
            if (state is VoiceState.Listening) {
                VoiceTransition(state.copy(phase = VoicePhase.STARTING, partialText = ""))
            } else {
                VoiceTransition(state)
            }

        is VoiceEvent.PartialResult -> partial(state, event.text)

        is VoiceEvent.FinalResult ->
            if (state is VoiceState.Listening) {
                when {
                    event.text.isNotBlank() -> VoiceTransition(VoiceState.Idle, listOf(VoiceEffect.CommitFinal(event.text)))
                    // No final text, but words were shown: they stay.
                    state.partialText.isNotBlank() -> VoiceTransition(VoiceState.Idle, listOf(VoiceEffect.EndPreview))
                    else -> VoiceTransition(
                        VoiceState.Error(VoiceError.NO_MATCH, VoiceCodes.EMPTY_RESULT),
                        listOf(VoiceEffect.EndPreview),
                    )
                }
            } else {
                VoiceTransition(state)
            }

        is VoiceEvent.RecognizerError ->
            if (state is VoiceState.Listening) {
                // A problem after words were shown costs nothing: they stay, and no error is raised.
                val next = if (state.partialText.isNotBlank()) VoiceState.Idle else VoiceState.Error(event.error, event.code)
                VoiceTransition(next, listOf(VoiceEffect.EndPreview))
            } else {
                VoiceTransition(state)
            }

        VoiceEvent.PermissionLost ->
            if (state is VoiceState.Listening) {
                VoiceTransition(
                    VoiceState.Unavailable(VoiceUnavailableReason.PERMISSION_MISSING),
                    listOf(VoiceEffect.EndPreview, VoiceEffect.RequestPermission),
                )
            } else {
                VoiceTransition(state)
            }

        VoiceEvent.StopRequested -> when {
            state !is VoiceState.Listening -> VoiceTransition(state)
            state.phase == VoicePhase.LISTENING ->
                VoiceTransition(state.copy(phase = VoicePhase.FINISHING), listOf(VoiceEffect.StopRecognizer))
            // Still starting (nothing heard yet), or a second tap while waiting for the text.
            else -> VoiceTransition(VoiceState.Idle, listOf(VoiceEffect.EndPreview))
        }

        VoiceEvent.CancelRequested ->
            if (state is VoiceState.Listening) {
                VoiceTransition(VoiceState.Idle, listOf(VoiceEffect.EndPreview))
            } else {
                VoiceTransition(VoiceState.Idle)
            }

        VoiceEvent.FieldBecameSensitive -> {
            val blocked = VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD)
            if (state is VoiceState.Listening) VoiceTransition(blocked, listOf(VoiceEffect.EndPreview)) else VoiceTransition(blocked)
        }
    }

    private fun start(state: VoiceState, event: VoiceEvent.StartRequested): VoiceTransition = when {
        state is VoiceState.Listening -> VoiceTransition(state)
        // Order matters: the privacy check comes first and touches nothing.
        event.guard is VoiceGuardDecision.Blocked ->
            VoiceTransition(VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD))
        !event.recognizerAvailable ->
            VoiceTransition(VoiceState.Unavailable(VoiceUnavailableReason.NO_RECOGNIZER))
        !event.hasPermission ->
            VoiceTransition(VoiceState.Unavailable(VoiceUnavailableReason.PERMISSION_MISSING), listOf(VoiceEffect.RequestPermission))
        else ->
            VoiceTransition(VoiceState.Listening(event.languageTag), listOf(VoiceEffect.StartRecognizer(event.languageTag)))
    }

    private fun partial(state: VoiceState, text: String): VoiceTransition {
        if (state !is VoiceState.Listening) return VoiceTransition(state)
        // Text can only arrive from a service that is listening, whether or not it said so.
        val phase = if (state.phase == VoicePhase.STARTING) VoicePhase.LISTENING else state.phase
        // Some services send an empty hypothesis now and then; it must not wipe what is shown.
        if (text.isBlank()) return VoiceTransition(state.copy(phase = phase))
        return VoiceTransition(state.copy(partialText = text, phase = phase), listOf(VoiceEffect.ShowPartial(text)))
    }
}
