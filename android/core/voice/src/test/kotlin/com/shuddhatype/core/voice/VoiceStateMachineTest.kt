package com.shuddhatype.core.voice

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class VoiceStateMachineTest {

    private val starting = VoiceState.Listening("ne-NP")
    private val listening = VoiceState.Listening("ne-NP", phase = VoicePhase.LISTENING)
    private val finishing = VoiceState.Listening("ne-NP", phase = VoicePhase.FINISHING)

    private fun start(
        guard: VoiceGuardDecision = VoiceGuardDecision.Allowed,
        hasPermission: Boolean = true,
        recognizerAvailable: Boolean = true,
    ) = VoiceEvent.StartRequested(guard, hasPermission, recognizerAvailable, "ne-NP")

    private fun reduce(state: VoiceState, event: VoiceEvent) = VoiceStateMachine.reduce(state, event)

    // ---- Starting --------------------------------------------------------------------------

    @Test
    fun `start from idle starts the recogniser but does not claim to be hearing yet`() {
        val transition = reduce(VoiceState.Idle, start())
        assertThat(transition.state).isEqualTo(VoiceState.Listening("ne-NP", phase = VoicePhase.STARTING))
        assertThat(transition.effects).containsExactly(VoiceEffect.StartRecognizer("ne-NP"))
    }

    @Test
    fun `start on a blocked field becomes unavailable and does nothing else`() {
        val blocked = VoiceGuardDecision.Blocked(VoiceBlockReason.PASSWORD_FIELD)
        val transition = reduce(VoiceState.Idle, start(guard = blocked))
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
        assertThat(transition.effects).isEmpty()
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
    fun `start while a dictation is running changes nothing`() {
        for (state in listOf(starting, listening.copy(partialText = "नम"), finishing)) {
            val transition = reduce(state, start())
            assertThat(transition.state).isEqualTo(state)
            assertThat(transition.effects).isEmpty()
        }
    }

    @Test
    fun `start works again after an error or an unavailable state`() {
        val states = listOf(
            VoiceState.Error(VoiceError.NETWORK, "2"),
            VoiceState.Unavailable(VoiceUnavailableReason.PERMISSION_MISSING),
            VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD),
        )
        for (state in states) {
            assertThat(reduce(state, start()).state).isEqualTo(starting)
        }
    }

    // ---- Phases ----------------------------------------------------------------------------

    @Test
    fun `the service saying it is ready turns starting into listening`() {
        assertThat(reduce(starting, VoiceEvent.RecognizerReady).state).isEqualTo(listening)
        // Said again later (or by "speech began"), it changes nothing.
        assertThat(reduce(finishing, VoiceEvent.RecognizerReady).state).isEqualTo(finishing)
        assertThat(reduce(VoiceState.Idle, VoiceEvent.RecognizerReady).state).isEqualTo(VoiceState.Idle)
    }

    @Test
    fun `the end of speech waits for the text`() {
        assertThat(reduce(listening, VoiceEvent.SpeechEnded).state).isEqualTo(finishing)
        assertThat(reduce(starting, VoiceEvent.SpeechEnded).state).isEqualTo(finishing)
        assertThat(reduce(VoiceState.Idle, VoiceEvent.SpeechEnded).state).isEqualTo(VoiceState.Idle)
    }

    @Test
    fun `switching to another speech service starts over without leaving the dictation`() {
        val transition = reduce(listening.copy(partialText = "x"), VoiceEvent.ServiceSwitched)
        assertThat(transition.state).isEqualTo(starting)
        assertThat(transition.effects).isEmpty()
        assertThat(reduce(VoiceState.Idle, VoiceEvent.ServiceSwitched).state).isEqualTo(VoiceState.Idle)
    }

    // ---- Results ---------------------------------------------------------------------------

    @Test
    fun `partial results update the state and are shown`() {
        val transition = reduce(listening, VoiceEvent.PartialResult("नमस्ते"))
        assertThat(transition.state).isEqualTo(listening.copy(partialText = "नमस्ते"))
        assertThat(transition.effects).containsExactly(VoiceEffect.ShowPartial("नमस्ते"))
    }

    @Test
    fun `text from a service that never said ready still counts as listening`() {
        val transition = reduce(starting, VoiceEvent.PartialResult("नमस्ते"))
        assertThat(transition.state).isEqualTo(listening.copy(partialText = "नमस्ते"))
    }

    @Test
    fun `an empty hypothesis does not wipe the words already shown`() {
        val shown = listening.copy(partialText = "नमस्ते")
        val transition = reduce(shown, VoiceEvent.PartialResult("  "))
        assertThat(transition.state).isEqualTo(shown)
        assertThat(transition.effects).isEmpty()
    }

    @Test
    fun `final result is committed and the state returns to idle`() {
        val transition = reduce(finishing.copy(partialText = "नमस्ते"), VoiceEvent.FinalResult("नमस्ते साथी"))
        assertThat(transition.state).isEqualTo(VoiceState.Idle)
        assertThat(transition.effects).containsExactly(VoiceEffect.CommitFinal("नमस्ते साथी"))
    }

    @Test
    fun `an empty final result keeps the words that were shown`() {
        val transition = reduce(finishing.copy(partialText = "नमस्ते"), VoiceEvent.FinalResult(" "))
        assertThat(transition.state).isEqualTo(VoiceState.Idle)
        assertThat(transition.effects).containsExactly(VoiceEffect.EndPreview)
    }

    @Test
    fun `an empty final result with nothing shown says that nothing was heard`() {
        val transition = reduce(finishing, VoiceEvent.FinalResult(""))
        assertThat(transition.state).isEqualTo(VoiceState.Error(VoiceError.NO_MATCH, VoiceCodes.EMPTY_RESULT))
        assertThat(transition.effects).containsExactly(VoiceEffect.EndPreview)
    }

    @Test
    fun `a recogniser error with nothing shown names the error and its code`() {
        val transition = reduce(listening, VoiceEvent.RecognizerError(VoiceError.NETWORK, "2"))
        assertThat(transition.state).isEqualTo(VoiceState.Error(VoiceError.NETWORK, "2"))
        assertThat(transition.effects).containsExactly(VoiceEffect.EndPreview)
    }

    @Test
    fun `a recogniser error after words were shown keeps them and raises nothing`() {
        val transition = reduce(listening.copy(partialText = "नम"), VoiceEvent.RecognizerError(VoiceError.NETWORK, "2"))
        assertThat(transition.state).isEqualTo(VoiceState.Idle)
        assertThat(transition.effects).containsExactly(VoiceEffect.EndPreview)
    }

    @Test
    fun `permission revoked while listening asks for it again`() {
        val transition = reduce(listening, VoiceEvent.PermissionLost)
        assertThat(transition.state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.PERMISSION_MISSING))
        assertThat(transition.effects).containsExactly(VoiceEffect.EndPreview, VoiceEffect.RequestPermission).inOrder()
    }

    @Test
    fun `late recogniser callbacks are ignored when not listening`() {
        val states = listOf(
            VoiceState.Idle,
            VoiceState.Error(VoiceError.AUDIO),
            VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD),
        )
        val lateEvents = listOf(
            VoiceEvent.PartialResult("late"),
            VoiceEvent.FinalResult("late"),
            VoiceEvent.RecognizerError(VoiceError.NETWORK),
            VoiceEvent.PermissionLost,
            VoiceEvent.StopRequested,
            VoiceEvent.RecognizerReady,
            VoiceEvent.SpeechEnded,
            VoiceEvent.ServiceSwitched,
        )
        for (state in states) {
            for (event in lateEvents) {
                val transition = reduce(state, event)
                assertThat(transition.state).isEqualTo(state)
                assertThat(transition.effects).isEmpty()
            }
        }
    }

    // ---- Stopping --------------------------------------------------------------------------

    @Test
    fun `stop while listening asks the recogniser for the text and waits for it`() {
        val transition = reduce(listening.copy(partialText = "नम"), VoiceEvent.StopRequested)
        assertThat(transition.state).isEqualTo(finishing.copy(partialText = "नम"))
        assertThat(transition.effects).containsExactly(VoiceEffect.StopRecognizer)
    }

    @Test
    fun `stop before the service is ready just ends the dictation`() {
        val transition = reduce(starting, VoiceEvent.StopRequested)
        assertThat(transition.state).isEqualTo(VoiceState.Idle)
        assertThat(transition.effects).containsExactly(VoiceEffect.EndPreview)
    }

    @Test
    fun `a second stop while waiting for the text ends the dictation and keeps what is shown`() {
        val transition = reduce(finishing.copy(partialText = "नम"), VoiceEvent.StopRequested)
        assertThat(transition.state).isEqualTo(VoiceState.Idle)
        assertThat(transition.effects).containsExactly(VoiceEffect.EndPreview)
    }

    @Test
    fun `cancel while listening ends the dictation and never takes words back`() {
        val transition = reduce(listening.copy(partialText = "नम"), VoiceEvent.CancelRequested)
        assertThat(transition.state).isEqualTo(VoiceState.Idle)
        assertThat(transition.effects).containsExactly(VoiceEffect.EndPreview)
    }

    @Test
    fun `cancel resets an error or unavailable state to idle without effects`() {
        for (state in listOf(VoiceState.Error(VoiceError.BUSY), VoiceState.Unavailable(VoiceUnavailableReason.NO_RECOGNIZER), VoiceState.Idle)) {
            val transition = reduce(state, VoiceEvent.CancelRequested)
            assertThat(transition.state).isEqualTo(VoiceState.Idle)
            assertThat(transition.effects).isEmpty()
        }
    }

    @Test
    fun `moving to a sensitive field while listening ends the dictation at once`() {
        val transition = reduce(listening.copy(partialText = "मेरो"), VoiceEvent.FieldBecameSensitive)
        assertThat(transition.state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD))
        assertThat(transition.effects).containsExactly(VoiceEffect.EndPreview)
    }

    @Test
    fun `sensitive field while idle only changes the state`() {
        val transition = reduce(VoiceState.Idle, VoiceEvent.FieldBecameSensitive)
        assertThat(transition.state).isEqualTo(VoiceState.Unavailable(VoiceUnavailableReason.SENSITIVE_FIELD))
        assertThat(transition.effects).isEmpty()
    }

    @Test
    fun `every way out of a dictation leaves the listening state`() {
        // The controller lets go of the microphone whenever the state stops being Listening,
        // so each ending must really leave it.
        val endings = listOf(
            VoiceEvent.FinalResult("text"),
            VoiceEvent.FinalResult(""),
            VoiceEvent.RecognizerError(VoiceError.AUDIO),
            VoiceEvent.PermissionLost,
            VoiceEvent.CancelRequested,
            VoiceEvent.FieldBecameSensitive,
        )
        for (state in listOf(starting, listening, finishing, listening.copy(partialText = "नम"))) {
            for (event in endings) {
                assertThat(reduce(state, event).state).isNotInstanceOf(VoiceState.Listening::class.java)
            }
        }
    }
}
