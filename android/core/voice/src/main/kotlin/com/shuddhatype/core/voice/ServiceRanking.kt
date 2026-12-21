package com.shuddhatype.core.voice

/**
 * Remembers, while the keyboard is running, which speech service worked for which language, so
 * the next dictation starts with one that works instead of failing over again.
 *
 * Kept in memory only: nothing about the user's speech is involved, and a fresh start simply
 * tries the phone's default service first again.
 */
class ServiceRanking {
    private class Record(var worked: Boolean = false, var softFailures: Int = 0, var hardFailure: Boolean = false)

    private val records = HashMap<String, Record>()

    /** [services] with the ones known to work first and the ones known to fail last. */
    fun order(services: List<SpeechService>, languageTag: String): List<SpeechService> =
        services.sortedBy { rank(records[key(it, languageTag)]) }

    /** Text came back. */
    fun onSuccess(service: SpeechService, languageTag: String) {
        val record = record(service, languageTag)
        record.worked = true
        record.softFailures = 0
        record.hardFailure = false
    }

    /** The service cannot do this language at all, has no microphone access, or does not answer. */
    fun onHardFailure(service: SpeechService, languageTag: String) {
        val record = record(service, languageTag)
        record.hardFailure = true
        record.worked = false
    }

    /** The service listened but returned nothing. Normal now and then; telling when it repeats. */
    fun onSoftFailure(service: SpeechService, languageTag: String) {
        record(service, languageTag).softFailures++
    }

    private fun rank(record: Record?): Int = when {
        record == null -> UNTRIED
        record.hardFailure -> BROKEN
        record.softFailures >= SOFT_LIMIT -> DOUBTFUL
        record.worked -> WORKED
        else -> UNTRIED
    }

    private fun record(service: SpeechService, languageTag: String): Record =
        records.getOrPut(key(service, languageTag)) { Record() }

    private fun key(service: SpeechService, languageTag: String) = languageTag + '|' + service.id

    private companion object {
        const val WORKED = 0
        const val UNTRIED = 1
        const val DOUBTFUL = 2
        const val BROKEN = 3

        /** This many empty results in a row and another service is tried first. */
        const val SOFT_LIMIT = 2
    }
}
