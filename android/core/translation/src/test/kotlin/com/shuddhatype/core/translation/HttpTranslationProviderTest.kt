package com.shuddhatype.core.translation

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

class HttpTranslationProviderTest {
    private lateinit var server: MockWebServer
    private lateinit var provider: HttpTranslationProvider

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
        provider = HttpTranslationProvider("test", OkHttpClient(), server.url("/translate"), authToken = { "t0k" })
    }

    @After fun tearDown() = server.shutdown()

    @Test fun postsLibreTranslateBodyAndParsesReply() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"translatedText":"Hello"}"""))
        assertThat(provider.translate("नमस्ते", "ne", "en")).isEqualTo("Hello")

        val recorded = server.takeRequest()
        assertThat(recorded.method).isEqualTo("POST")
        assertThat(recorded.getHeader("Authorization")).isEqualTo("Bearer t0k")
        val body = recorded.body.readUtf8()
        assertThat(body).contains("\"q\":\"नमस्ते\"")
        assertThat(body).contains("\"source\":\"ne\"")
        assertThat(body).contains("\"target\":\"en\"")
        assertThat(body).contains("\"format\":\"text\"")
    }

    @Test fun mapsHttpErrors() {
        server.enqueue(MockResponse().setResponseCode(429))
        assertThat(kindOf()).isEqualTo(TranslationException.Kind.RATE_LIMITED)
        server.enqueue(MockResponse().setResponseCode(503))
        assertThat(kindOf()).isEqualTo(TranslationException.Kind.SERVER)
        server.enqueue(MockResponse().setResponseCode(400))
        assertThat(kindOf()).isEqualTo(TranslationException.Kind.CLIENT)
        server.enqueue(MockResponse().setResponseCode(200).setBody("not json"))
        assertThat(kindOf()).isEqualTo(TranslationException.Kind.BAD_RESPONSE)
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"error":"x"}"""))
        assertThat(kindOf()).isEqualTo(TranslationException.Kind.BAD_RESPONSE)
    }

    private fun kindOf(): TranslationException.Kind =
        assertThrows(TranslationException::class.java) { runBlocking { provider.translate("a b", "en", "ne") } }.kind
}
