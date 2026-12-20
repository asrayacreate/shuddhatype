package com.shuddhatype.core.translation

/** Durable cache of past translations (Room on Android). Calls run off the main thread. */
interface TranslationDiskCache {
    suspend fun get(key: String): String?
    suspend fun put(key: String, value: String)
}

/** Small synchronized LRU for the hot path; no Android dependency. */
internal class MemoryLru(private val capacity: Int) {
    private val map = object : LinkedHashMap<String, String>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > capacity
    }

    @Synchronized fun get(key: String): String? = map[key]

    @Synchronized fun put(key: String, value: String) {
        map[key] = value
    }

    @Synchronized fun clear() = map.clear()
}

/**
 * Stops calling a failing backend for a while: after [threshold] consecutive failures the circuit
 * opens for [openMillis]; then one trial request is allowed, and a failure re-opens it at once.
 */
internal class CircuitBreaker(
    private val threshold: Int,
    private val openMillis: Long,
    private val clock: () -> Long,
) {
    private var failures = 0
    private var openUntil = 0L
    private var trial = false

    @Synchronized fun allowRequest(): Boolean {
        if (openUntil == 0L) return true
        if (clock() < openUntil) return false
        trial = true
        return true
    }

    @Synchronized fun recordSuccess() {
        failures = 0; openUntil = 0L; trial = false
    }

    @Synchronized fun recordFailure() {
        failures++
        if (trial || failures >= threshold) {
            openUntil = clock() + openMillis
            failures = 0
            trial = false
        }
    }
}
