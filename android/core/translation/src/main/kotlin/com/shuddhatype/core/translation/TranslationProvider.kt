package com.shuddhatype.core.translation

/** One translation backend. Implementations must be cancellable and must not log the text. */
interface TranslationProvider {
    /** Stable identifier for metrics and debugging. */
    val id: String

    /**
     * Translates [text] from [source] to [target] (ISO codes).
     * @throws TranslationException on any failure.
     */
    suspend fun translate(text: String, source: String, target: String): String
}

class TranslationException(
    val kind: Kind,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    enum class Kind { NETWORK, RATE_LIMITED, SERVER, CLIENT, BAD_RESPONSE }
}

/** Reports connectivity. Implemented with ConnectivityManager on Android. */
fun interface NetworkMonitor {
    fun isOnline(): Boolean
}
