package com.shuddhatype.core.voice

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ServiceRankingTest {
    private val default = SpeechService(SpeechService.DEFAULT)
    private val google = SpeechService("com.google.android.googlequicksearchbox/.Recognizer")
    private val offline = SpeechService("com.google.android.tts/.Recognizer")
    private val all = listOf(default, google, offline)
    private val ranking = ServiceRanking()

    @Test
    fun `nothing known keeps the phone's own order, default first`() {
        assertThat(ranking.order(all, "ne-NP")).containsExactlyElementsIn(all).inOrder()
    }

    @Test
    fun `a service that worked goes first for that language only`() {
        ranking.onSuccess(google, "ne-NP")
        assertThat(ranking.order(all, "ne-NP")).containsExactly(google, default, offline).inOrder()
        assertThat(ranking.order(all, "en-US")).containsExactlyElementsIn(all).inOrder()
    }

    @Test
    fun `a service that cannot do the language goes last`() {
        ranking.onHardFailure(default, "ne-NP")
        assertThat(ranking.order(all, "ne-NP")).containsExactly(google, offline, default).inOrder()
    }

    @Test
    fun `one empty result changes nothing but two in a row let another service go first`() {
        ranking.onSoftFailure(default, "ne-NP")
        assertThat(ranking.order(all, "ne-NP")).containsExactlyElementsIn(all).inOrder()
        ranking.onSoftFailure(default, "ne-NP")
        assertThat(ranking.order(all, "ne-NP")).containsExactly(google, offline, default).inOrder()
    }

    @Test
    fun `a doubtful service is still tried before a broken one`() {
        ranking.onHardFailure(default, "ne-NP")
        repeat(2) { ranking.onSoftFailure(google, "ne-NP") }
        assertThat(ranking.order(all, "ne-NP")).containsExactly(offline, google, default).inOrder()
    }

    @Test
    fun `success forgives earlier failures`() {
        ranking.onHardFailure(default, "ne-NP")
        repeat(3) { ranking.onSoftFailure(default, "ne-NP") }
        ranking.onSuccess(default, "ne-NP")
        assertThat(ranking.order(all, "ne-NP")).containsExactlyElementsIn(all).inOrder()
        ranking.onSoftFailure(default, "ne-NP")
        assertThat(ranking.order(all, "ne-NP").first()).isEqualTo(default)
    }

    @Test
    fun `a service that worked before but keeps returning nothing loses its place`() {
        ranking.onSuccess(google, "ne-NP")
        repeat(2) { ranking.onSoftFailure(google, "ne-NP") }
        assertThat(ranking.order(all, "ne-NP")).containsExactly(default, offline, google).inOrder()
    }
}
