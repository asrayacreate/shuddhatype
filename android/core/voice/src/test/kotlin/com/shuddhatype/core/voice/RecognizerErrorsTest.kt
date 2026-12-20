package com.shuddhatype.core.voice

import android.speech.SpeechRecognizer
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RecognizerErrorsTest {

    @Test
    fun `missing permission is reported separately from other errors`() {
        assertThat(RecognizerErrors.toVoiceError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)).isNull()
    }

    @Test
    fun `platform error codes map to user-facing errors`() {
        val expected = mapOf(
            SpeechRecognizer.ERROR_NO_MATCH to VoiceError.NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT to VoiceError.SPEECH_TIMEOUT,
            SpeechRecognizer.ERROR_NETWORK to VoiceError.NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT to VoiceError.NETWORK,
            SpeechRecognizer.ERROR_AUDIO to VoiceError.AUDIO,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY to VoiceError.BUSY,
            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS to VoiceError.BUSY,
            SpeechRecognizer.ERROR_SERVER to VoiceError.SERVICE,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED to VoiceError.SERVICE,
            SpeechRecognizer.ERROR_CLIENT to VoiceError.SERVICE,
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED to VoiceError.LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE to VoiceError.LANGUAGE_NOT_SUPPORTED,
        )
        for ((code, error) in expected) {
            assertThat(RecognizerErrors.toVoiceError(code)).isEqualTo(error)
        }
    }

    @Test
    fun `unknown codes do not crash`() {
        assertThat(RecognizerErrors.toVoiceError(9999)).isEqualTo(VoiceError.UNKNOWN)
    }

    @Test
    fun `only an unsupported language is not worth retrying`() {
        assertThat(VoiceError.entries.filterNot { it.retryable }).containsExactly(VoiceError.LANGUAGE_NOT_SUPPORTED)
    }
}
