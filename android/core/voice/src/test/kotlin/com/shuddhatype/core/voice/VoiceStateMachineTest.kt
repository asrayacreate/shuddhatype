package com.shuddhatype.core.voice

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class VoiceStateMachineTest {

    private val listening = VoiceState.Listening("ne-NP")

    private fun start(
        guard: VoiceGuardDecision = VoiceGuardDecision.Allowed,
        hasPermission: Boolean = true,
        recognizerAvailable: Boolean = true,
    ) = VoiceEvent.StartRequested(guard, hasPermission, recognizerAvailable, "ne-NP")

    private fun reduce(state: VoiceState, event: VoiceEvent) = VoiceStateMachine.reduce(state, event)

    @Test
    fun `start from idle begins listening and starts the recogniser`() {
        val transition = reduce(VoiceState.Idle, start())
        assertThat(transition.state).isEqualTo(listening)
        assertThat(transition.effects).containsExactly(VoiceEffect.StartRecognizer("ne-NP"))
    }

    @Test
    fun `start on a blocked field becomes unavailable and does nothing else`() {
        val transition = reduce(VoiceState.Idle, start(guard = VoiceGuardDecision.Blocked(VoiceBlockReason.PASSWORD_FIELD)))
        assertThat(transition.state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD))
        assertThat(transition.effects).isEmpty()
    }

    @Test
    fun `a blocked field never asks for the microphone permission`() {
        val transition = reduce(
            VoiceState.Idle,
            start(guard = VoiceGuardDecision.Blocked(VoiceBlockReason.NUMERIC_FIELD), hasPermission = false, recognizerAvailable = false),
        )
        assertThat(transition.state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD))
        assertThat(transition.effects).doesNotContain(VoiceEffect.RequestPermission)
    }

    @Test
    fun `start without a recognition service becomes unavailable`() {
        val transition = reduce(VoiceState.Idle, start(recognizerAvailable = false))
        assertThat(transition.state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.NO_RECOGNIZER))
        assertThat(transition.effects).isEmpty()
    }

    @Test
    fun `start without permission asks for it and does not start the recogniser`() {
        val transition = reduce(VoiceState.Idle, start(hasPermission = false))
        assertThat(transition.state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.PERMISSION_MISSING))
        assertThat(transition.effects).containsExactly(VoiceEffect.RequestPermission)
    }

    @Test
    fun `start while already listening changes nothing`() {
        val current = listening.copy(partialText = "नम")
        val transition = reduce(current, start())
        assertThat(transition.state).isEqualTo(current)
        assertThat(transition.effects).isEmpty()
    }

    @Test
    fun `start works again after an error or an unavailable state`() {
        val retryFrom = listOf(
            VoiceState.Error(VoiceError.NO_MATCH),
            VoiceState.Unavailable(VoiceUnavailableReason.PERMISSION_MISSING),
            VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD),
        )
        for (state in retryFrom) {
            assertThat(reduce(state, start()).state).isEqualTo(listening)
        }
    }

    @Test
    fun `partial results update the state and are shown`() {
        val transition = reduce(listening, VoiceEvent.PartialResult("नमस्ते"))
        assertThat(transition.state).isEqualTo(listening.copy(partialText = "नमस्ते"))
        assertThat(transition.effects).containsExactly(VoiceEffect.ShowPartial("नमस्ते"))
    }

    @Test
    fun `final result is committed and the state returns to idle`() {
        val transition = reduce(listening.copy(partialText = "नमस्ते"), VoiceEvent.FinalResult("नमस्ते साथी"))
        assertThat(transition.state).isEqualTo(VoiceState.Idle)
        assertThat(transition.effects).containsExactly(VoiceEffect.CommitFinal("नमस्ते साथी"))
    }

    @Test
    fun `blank final result clears the preview instead of committing`() {
        val transition = reduce(listening, VoiceEvent.FinalResult("  "))
        assertThat(transition.state).isEqualTo(VoiceState.Idle)
        assertThat(transition.effects).containsExactly(VoiceEffect.ClearPartial)
    }

    @Test
    fun `recogniser error while listening shows the error and clears the preview`() {
        val transition = reduce(listening, VoiceEvent.RecognizerError(VoiceError.NETWORK))
        assertThat(transition.state).isEqualTo(VoiceState.Error(VoiceError.NETWORK))
        assertThat(transition.effects).containsExactly(VoiceEffect.ClearPartial)
    }

    @Test
    fun `permission revoked while listening asks for it again`() {
        val transition = reduce(listening, VoiceEvent.PermissionLost)
        assertThat(transition.state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.PERMISSION_MISSING))
        assertThat(transition.effects).containsExactly(VoiceEffect.ClearPartial, VoiceEffect.RequestPermission).inOrder()
    }

    @Test
    fun `late recogniser callbacks are ignored when not listening`() {
        val lateEvents = listOf(
            VoiceEvent.PartialResult("x"),
            VoiceEvent.FinalResult("x"),
            VoiceEvent.RecognizerError(VoiceError.AUDIO),
            VoiceEvent.PermissionLost,
            VoiceEvent.StopRequested,
        )
        val states = listOf(
            VoiceState.Idle,
            VoiceState.Error(VoiceError.NO_MATCH),
            VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD),
        )
        for (state in states) {
            for (event in lateEvents) {
                val transition = reduce(state, event)
                assertThat(transition.state).isEqualTo(state)
                assertThat(transition.effects).isEmpty()
            }
        }
    }

    @Test
    fun `stop while listening asks the recogniser to finish and keeps listening for the result`() {
        val transition = reduce(listening, VoiceEvent.StopRequested)
        assertThat(transition.state).isEqualTo(listening)
        assertThat(transition.effects).containsExactly(VoiceEffect.StopRecognizer)
    }

    @Test
    fun `cancel while listening drops the recogniser and the preview`() {
        val transition = reduce(listening.copy(partialText = "नम"), VoiceEvent.CancelRequested)
        assertThat(transition.state).isEqualTo(VoiceState.Idle)
        assertThat(transition.effects).containsExactly(VoiceEffect.CancelRecognizer, VoiceEffect.ClearPartial).inOrder()
    }

    @Test
    fun `cancel resets an error or unavailable state to idle without effects`() {
        for (state in listOf(VoiceState.Error(VoiceError.BUSY), VoiceState.Unavailable(VoiceUnavailableReason.NO_RECOGNIZER))) {
            val transition = reduce(state, VoiceEvent.CancelRequested)
            assertThat(transition.state).isEqualTo(VoiceState.Idle)
            assertThat(transition.effects).isEmpty()
        }
    }

    @Test
    fun `moving to a sensitive field while listening stops the microphone at once`() {
        val transition = reduce(listening.copy(partialText = "मेरो"), VoiceEvent.FieldBecameSensitive)
        assertThat(transition.state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD))
        assertThat(transition.effects).containsExactly(VoiceEffect.CancelRecognizer, VoiceEffect.ClearPartial).inOrder()
    }

    @Test
    fun `sensitive field while idle only changes the state`() {
        val transition = reduce(VoiceState.Idle, VoiceEvent.FieldBecameSensitive)
        assertThat(transition.state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD))
        assertThat(transition.effects).isEmpty()
    }
}
