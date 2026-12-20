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

    data class PartialResult(val text: String) : VoiceEvent
    data class FinalResult(val text: String) : VoiceEvent
    data class RecognizerError(val error: VoiceError) : VoiceEvent

    /** The recogniser reported that RECORD_AUDIO is missing (it can be revoked at any time). */
    data object PermissionLost : VoiceEvent

    /** The mic button was tapped while listening: finish and deliver what was heard. */
    data object StopRequested : VoiceEvent

    /** Keyboard hidden or field changed: drop everything. */
    data object CancelRequested : VoiceEvent

    /** Focus moved to a field where voice is not allowed. */
    data object FieldBecameSensitive : VoiceEvent
}

/** What the controller must do as a result of a transition. */
sealed interface VoiceEffect {
    data class StartRecognizer(val languageTag: String) : VoiceEffect
    data object StopRecognizer : VoiceEffect
    data object CancelRecognizer : VoiceEffect
    data class ShowPartial(val text: String) : VoiceEffect
    data class CommitFinal(val text: String) : VoiceEffect
    data object ClearPartial : VoiceEffect
    data object RequestPermission : VoiceEffect
}

data class VoiceTransition(val state: VoiceState, val effects: List<VoiceEffect> = emptyList())

/**
 * The whole voice-typing behaviour as a pure function: (state, event) -> (state, effects).
 * No Android types, no threads; the controller executes the effects on the main thread.
 *
 * Late recogniser callbacks (a result arriving after cancel) are ignored because results are
 * only accepted while [VoiceState.Listening].
 */
object VoiceStateMachine {

    fun reduce(state: VoiceState, event: VoiceEvent): VoiceTransition = when (event) {
        is VoiceEvent.StartRequested -> start(state, event)

        is VoiceEvent.PartialResult ->
            if (state is VoiceState.Listening) {
                VoiceTransition(state.copy(partialText = event.text), listOf(VoiceEffect.ShowPartial(event.text)))
            } else {
                VoiceTransition(state)
            }

        is VoiceEvent.FinalResult ->
            if (state is VoiceState.Listening) {
                val effect = if (event.text.isBlank()) VoiceEffect.ClearPartial else VoiceEffect.CommitFinal(event.text)
                VoiceTransition(VoiceState.Idle, listOf(effect))
            } else {
                VoiceTransition(state)
            }

        is VoiceEvent.RecognizerError ->
            if (state is VoiceState.Listening) {
                VoiceTransition(VoiceState.Error(event.error), listOf(VoiceEffect.ClearPartial))
            } else {
                VoiceTransition(state)
            }

        VoiceEvent.PermissionLost ->
            if (state is VoiceState.Listening) {
                VoiceTransition(
                    VoiceState.Unavailable(VoiceUnavailableReason.PERMISSION_MISSING),
                    listOf(VoiceEffect.ClearPartial, VoiceEffect.RequestPermission),
                )
            } else {
                VoiceTransition(state)
            }

        VoiceEvent.StopRequested ->
            if (state is VoiceState.Listening) VoiceTransition(state, listOf(VoiceEffect.StopRecognizer)) else VoiceTransition(state)

        VoiceEvent.CancelRequested ->
            if (state is VoiceState.Listening) {
                VoiceTransition(VoiceState.Idle, listOf(VoiceEffect.CancelRecognizer, VoiceEffect.ClearPartial))
            } else {
                VoiceTransition(VoiceState.Idle)
            }

        VoiceEvent.FieldBecameSensitive -> {
            val blocked = VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD)
            if (state is VoiceState.Listening) {
                VoiceTransition(blocked, listOf(VoiceEffect.CancelRecognizer, VoiceEffect.ClearPartial))
            } else {
                VoiceTransition(blocked)
            }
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
}
