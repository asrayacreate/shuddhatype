package com.shuddhatype.core.suggest

import com.shuddhatype.core.common.TextClassifier
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentSkipListMap
import kotlin.math.ln
import kotlin.math.pow

/** Usage statistics for one learned item. */
data class UsageStat(val count: Int, val lastUsedMillis: Long)

data class WordStat(val word: String, val stat: UsageStat)
data class BigramStat(val previous: String, val word: String, val stat: UsageStat)
data class RomanChoiceStat(val phoneticKey: String, val word: String, val stat: UsageStat)

data class PersonalSnapshot(
    val words: List<WordStat> = emptyList(),
    val bigrams: List<BigramStat> = emptyList(),
    val romanChoices: List<RomanChoiceStat> = emptyList(),
)

/** One learning step, persisted in batches by [LearningRecorder]. */
sealed interface LearningEvent {
    val atMillis: Long

    data class WordUsed(val word: String, override val atMillis: Long) : LearningEvent
    data class BigramUsed(val previous: String, val word: String, override val atMillis: Long) : LearningEvent
    data class RomanChosen(val phoneticKey: String, val word: String, override val atMillis: Long) : LearningEvent
}

/** Durable storage of the personal model (data:storage on Android). All methods run off the main thread. */
interface PersonalModelStore {
    suspend fun load(): PersonalSnapshot
    suspend fun apply(events: List<LearningEvent>)
    suspend fun clearAll()
}

/** Decides whether a committed token may be learned at all. */
object LearningFilter {
    private const val MIN_LENGTH = 2
    private const val MAX_LENGTH = 32

    fun canLearn(word: String): Boolean =
        word.length in MIN_LENGTH..MAX_LENGTH &&
            word.none { it.isWhitespace() } &&
            word.any { it.isLetter() } &&
            !TextClassifier.looksSensitive(word)
}

/**
 * The on-device personal model: words the user types, which word follows which, and which
 * Devanagari word the user picks for a Roman spelling. Counts fade with a half-life so old
 * habits give way to new ones.
 *
 * Thread-safe: reads happen on the suggestion thread while writes come from the main thread.
 * Nothing here leaves the device.
 */
class PersonalModel(
    private val clock: () -> Long = System::currentTimeMillis,
    private val halfLifeMillis: Long = DEFAULT_HALF_LIFE_MILLIS,
) {
    private val words = ConcurrentSkipListMap<String, UsageStat>()
    private val bigrams = ConcurrentHashMap<String, ConcurrentHashMap<String, UsageStat>>()
    private val romanChoices = ConcurrentHashMap<String, ConcurrentHashMap<String, UsageStat>>()

    val wordCount: Int get() = words.size

    fun load(snapshot: PersonalSnapshot) {
        clear()
        snapshot.words.forEach { words[it.word] = it.stat }
        snapshot.bigrams.forEach { bigrams.getOrPut(it.previous) { ConcurrentHashMap() }[it.word] = it.stat }
        snapshot.romanChoices.forEach { romanChoices.getOrPut(it.phoneticKey) { ConcurrentHashMap() }[it.word] = it.stat }
    }

    fun clear() {
        words.clear(); bigrams.clear(); romanChoices.clear()
    }

    /**
     * Records a committed word and returns the events to persist; empty when the word must not
     * be learned.
     */
    fun learn(word: String, previous: String?, phoneticKey: String?): List<LearningEvent> {
        if (!LearningFilter.canLearn(word)) return emptyList()
        val now = clock()
        val events = ArrayList<LearningEvent>(3)
        words.merge(word, UsageStat(1, now), ::bump)
        events += LearningEvent.WordUsed(word, now)
        if (previous != null && LearningFilter.canLearn(previous)) {
            bigrams.getOrPut(previous) { ConcurrentHashMap() }.merge(word, UsageStat(1, now), ::bump)
            events += LearningEvent.BigramUsed(previous, word, now)
        }
        if (!phoneticKey.isNullOrEmpty()) {
            romanChoices.getOrPut(phoneticKey) { ConcurrentHashMap() }.merge(word, UsageStat(1, now), ::bump)
            events += LearningEvent.RomanChosen(phoneticKey, word, now)
        }
        return events
    }

    /** Forgets one word everywhere (long-press "remove suggestion"). */
    fun forget(word: String) {
        words.remove(word)
        bigrams.remove(word)
        bigrams.values.forEach { it.remove(word) }
        romanChoices.values.forEach { it.remove(word) }
    }

    /** ln(1 + decayed count) of a word; 0 when unknown. */
    fun wordScore(word: String): Double = words[word]?.let { ln(1.0 + decayed(it)) } ?: 0.0

    fun bigramScore(previous: String?, word: String): Double {
        if (previous == null) return 0.0
        return bigrams[previous]?.get(word)?.let { ln(1.0 + decayed(it)) } ?: 0.0
    }

    fun romanChoiceScore(phoneticKey: String, word: String): Double =
        romanChoices[phoneticKey]?.get(word)?.let { ln(1.0 + decayed(it)) } ?: 0.0

    fun romanChoicesFor(phoneticKey: String): Map<String, Double> =
        romanChoices[phoneticKey]?.mapValues { ln(1.0 + decayed(it.value)) }.orEmpty()

    /** Learned words that start with [prefix], best first. */
    fun wordsWithPrefix(prefix: String, limit: Int): List<Pair<String, Double>> {
        if (prefix.isEmpty()) return emptyList()
        return words.subMap(prefix, true, prefix + '\uFFFF', false).entries
            .asSequence()
            .take(MAX_PREFIX_SCAN)
            .map { it.key to ln(1.0 + decayed(it.value)) }
            .sortedByDescending { it.second }
            .take(limit)
            .toList()
    }

    fun nextWords(previous: String, limit: Int): List<Pair<String, Double>> =
        bigrams[previous]?.entries
            ?.map { it.key to ln(1.0 + decayed(it.value)) }
            ?.sortedByDescending { it.second }
            ?.take(limit)
            .orEmpty()

    private fun bump(old: UsageStat, new: UsageStat) =
        UsageStat(old.count + new.count, maxOf(old.lastUsedMillis, new.lastUsedMillis))

    private fun decayed(stat: UsageStat): Double {
        val age = (clock() - stat.lastUsedMillis).coerceAtLeast(0L)
        return stat.count * 0.5.pow(age.toDouble() / halfLifeMillis)
    }

    companion object {
        const val DEFAULT_HALF_LIFE_MILLIS: Long = 30L * 24 * 60 * 60 * 1000
        private const val MAX_PREFIX_SCAN = 2_000
    }
}
