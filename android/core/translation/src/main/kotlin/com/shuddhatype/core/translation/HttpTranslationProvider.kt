package com.shuddhatype.core.translation

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resumeWithException

/**
 * Calls a LibreTranslate-compatible endpoint: `POST {q, source, target, format}` returning
 * `{translatedText}`.
 *
 * Point [endpoint] at your own backend (a thin proxy in front of Google Cloud Translation,
 * LibreTranslate or another engine). Never ship a third-party API key inside the APK: it can be
 * extracted. [authToken] is for a short-lived token your backend issues, if it needs one.
 */
class HttpTranslationProvider(
    override val id: String,
    private val client: OkHttpClient,
    private val endpoint: HttpUrl,
    private val authToken: (() -> String?)? = null,
    private val json: Json = DefaultJson,
) : TranslationProvider {

    @Serializable
    internal data class Body(val q: String, val source: String, val target: String, val format: String = "text")

    @Serializable
    internal data class Reply(
        @SerialName("translatedText") val translatedText: String? = null,
        val error: String? = null,
    )

    override suspend fun translate(text: String, source: String, target: String): String {
        val payload = json.encodeToString(Body.serializer(), Body(text, source, target))
        val request = Request.Builder()
            .url(endpoint)
            .header("Accept", "application/json")
            .apply { authToken?.invoke()?.let { header("Authorization", "Bearer $it") } }
            .post(payload.toRequestBody(JSON))
            .build()

        client.newCall(request).await().use { response ->
            when {
                response.code == 429 -> throw TranslationException(TranslationException.Kind.RATE_LIMITED, "HTTP 429")
                response.code in 500..599 -> throw TranslationException(TranslationException.Kind.SERVER, "HTTP ${response.code}")
                !response.isSuccessful -> throw TranslationException(TranslationException.Kind.CLIENT, "HTTP ${response.code}")
            }
            val raw = try {
                response.body.string()
            } catch (e: IOException) {
                throw TranslationException(TranslationException.Kind.NETWORK, "Reading response failed", e)
            }
            val reply = try {
                json.decodeFromString(Reply.serializer(), raw)
            } catch (e: IllegalArgumentException) {
                throw TranslationException(TranslationException.Kind.BAD_RESPONSE, "Malformed response", e)
            }
            return reply.translatedText?.takeIf { it.isNotBlank() }
                ?: throw TranslationException(TranslationException.Kind.BAD_RESPONSE, "No translation in response")
        }
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()

        val DefaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            explicitNulls = false
        }
    }
}

/** Suspends until the call completes; cancelling the coroutine cancels the HTTP call. */
internal suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isCancelled) return
            continuation.resumeWithException(TranslationException(TranslationException.Kind.NETWORK, "Request failed", e))
        }

        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { _, value, _ -> value.close() }
        }
    })
}
