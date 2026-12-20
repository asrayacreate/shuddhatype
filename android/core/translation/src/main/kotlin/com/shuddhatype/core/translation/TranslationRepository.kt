package com.shuddhatype.core.translation

import com.shuddhatype.core.common.SafeLog
import com.shuddhatype.core.common.TextClassifier
import com.shuddhatype.core.transliteration.Transliterator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The one entry point for translation. Order of attempts, cheapest first:
 *
 *   validate (empty, too long, sensitive) -> memory LRU -> disk cache -> offline phrasebook
 *   -> network check -> circuit breaker -> providers in order, each with a timeout
 *
 * Every failure becomes a [TranslationOutcome.Unavailable] with a reason the UI can show; this
 * never throws except for coroutine cancellation. Callers must check the field's privacy policy
 * and the user's consent before calling: this class does not know which field is focused.
 */
class TranslationRepository(
    private val providers: List<TranslationProvider>,
    private val network: NetworkMonitor,
    private val romanToDevanagari: Transliterator,
    private val diskCache: TranslationDiskCache? = null,
    private val phrasebook: OfflinePhrasebook = OfflinePhrasebook.default(),
    private val config: Config = Config(),
    clock: () -> Long = System::currentTimeMillis,
) {
    data class Config(
        val timeoutMillis: Long = 2_500,
        val maxChars: Int = 500,
        val memoryEntries: Int = 256,
        val breakerThreshold: Int = 3,
        val breakerOpenMillis: Long = 60_000,
    )

    private val memory = MemoryLru(config.memoryEntries)
    private val breaker = CircuitBreaker(config.breakerThreshold, config.breakerOpenMillis, clock)

    suspend fun translate(request: TranslationRequest): TranslationOutcome {
        val cleaned = request.text.trim().replace(WHITESPACE, " ")
        if (cleaned.isEmpty()) return unavailable(UnavailableReason.EMPTY)
        if (cleaned.length > config.maxChars) return unavailable(UnavailableReason.TOO_LONG)
        if (cleaned.split(' ').any(TextClassifier::looksSensitive)) return unavailable(UnavailableReason.SENSITIVE)

        val (text, source) = resolveSource(cleaned, request.source)
        val target = request.targetLanguage.trim().lowercase()
        if (source == target) return unavailable(UnavailableReason.SAME_LANGUAGE)
        val key = "$source|$target|$text"

        memory.get(key)?.let { return TranslationOutcome.Success(it, source, TranslationOrigin.MEMORY_CACHE) }
        readDisk(key)?.let {
            memory.put(key, it)
            return TranslationOutcome.Success(it, source, TranslationOrigin.DISK_CACHE)
        }
        phrasebook.lookup(source, target, text)?.let {
            return TranslationOutcome.Success(it, source, TranslationOrigin.PHRASEBOOK)
        }
        if (providers.isEmpty()) return unavailable(UnavailableReason.NOT_CONFIGURED)
        if (!network.isOnline()) return unavailable(UnavailableReason.OFFLINE)
        if (!breaker.allowRequest()) return unavailable(UnavailableReason.TEMPORARILY_UNAVAILABLE)

        var lastReason = UnavailableReason.FAILED
        for (provider in providers) {
            val translated = try {
                withTimeoutOrNull(config.timeoutMillis) { provider.translate(text, source, target) }
            } catch (e: TranslationException) {
                lastReason = e.kind.toReason()
                SafeLog.w(TAG) { "Provider ${provider.id} failed: ${e.kind}" }
                continue
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastReason = UnavailableReason.FAILED
                SafeLog.w(TAG, e) { "Provider ${provider.id} crashed" }
                continue
            }
            if (translated == null) {
                lastReason = UnavailableReason.TIMEOUT
                continue
            }
            breaker.recordSuccess()
            memory.put(key, translated)
            writeDisk(key, translated)
            return TranslationOutcome.Success(translated, source, TranslationOrigin.NETWORK)
        }
        breaker.recordFailure()
        return unavailable(lastReason)
    }

    fun clearMemory() = memory.clear()

    private fun resolveSource(text: String, source: SourceLanguage): Pair<String, String> = when (source) {
        SourceLanguage.NEPALI -> text to "ne"
        SourceLanguage.ENGLISH -> text to "en"
        SourceLanguage.ROMAN_NEPALI -> romanToDevanagari.transliterate(text) to "ne"
        SourceLanguage.AUTO -> text to if (TextClassifier.containsDevanagari(text)) "ne" else "en"
    }

    private suspend fun readDisk(key: String): String? {
        val cache = diskCache ?: return null
        return try {
            cache.get(key)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SafeLog.w(TAG, e) { "Translation cache read failed" }
            null
        }
    }

    private suspend fun writeDisk(key: String, value: String) {
        val cache = diskCache ?: return
        try {
            cache.put(key, value)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SafeLog.w(TAG, e) { "Translation cache write failed" }
        }
    }

    private fun unavailable(reason: UnavailableReason) = TranslationOutcome.Unavailable(reason)

    private fun TranslationException.Kind.toReason(): UnavailableReason = when (this) {
        TranslationException.Kind.RATE_LIMITED -> UnavailableReason.RATE_LIMITED
        TranslationException.Kind.NETWORK -> UnavailableReason.OFFLINE
        else -> UnavailableReason.FAILED
    }

    private companion object {
        const val TAG = "Translation"
        val WHITESPACE = Regex("\\s+")
    }
}
