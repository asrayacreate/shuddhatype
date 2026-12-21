package com.shuddhatype.data.storage

import androidx.datastore.core.DataStore
import com.shuddhatype.core.common.SafeLog
import com.shuddhatype.core.suggest.BigramStat
import com.shuddhatype.core.suggest.LearningEvent
import com.shuddhatype.core.suggest.PersonalModel
import com.shuddhatype.core.suggest.PersonalModelStore
import com.shuddhatype.core.suggest.PersonalSnapshot
import com.shuddhatype.core.suggest.RomanChoiceStat
import com.shuddhatype.core.suggest.UsageStat
import com.shuddhatype.core.suggest.WordStat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.IOException
import kotlin.math.pow

/** How much the keyboard may remember. When a limit is passed, the least used, oldest items go. */
data class PersonalModelLimits(
    val maxWords: Int = 5_000,
    val maxBigrams: Int = 15_000,
    val maxRomanChoices: Int = 5_000,
    val halfLifeMillis: Long = PersonalModel.DEFAULT_HALF_LIFE_MILLIS,
) {
    init {
        require(maxWords > 0 && maxBigrams > 0 && maxRomanChoices > 0 && halfLifeMillis > 0) { "Limits must be positive" }
    }
}

@Serializable
internal data class StatFile(
    @SerialName("c") val count: Int,
    @SerialName("t") val lastUsedMillis: Long,
)

/** The personal model file: learned words, which word follows which, and Roman spelling choices. */
@Serializable
internal data class PersonalModelFile(
    val version: Int = PERSONAL_MODEL_VERSION,
    /**
     * When the user last erased the learned data. Learning steps recorded before this moment
     * are dropped, so a write that was still waiting cannot bring erased words back.
     */
    val clearedAtMillis: Long = 0,
    val words: Map<String, StatFile> = emptyMap(),
    /** previous word -> next word -> usage. */
    val bigrams: Map<String, Map<String, StatFile>> = emptyMap(),
    /** phonetic key of the Roman spelling -> chosen Devanagari word -> usage. */
    val romanChoices: Map<String, Map<String, StatFile>> = emptyMap(),
)

internal const val PERSONAL_MODEL_VERSION = 1

/** Pure functions over [PersonalModelFile]; every one returns a new value and changes nothing. */
internal object PersonalModelOps {
    const val MAX_COUNT = 1_000_000

    /** Adds [events] to [file]. Rejected events are dropped; with nothing to add the file is returned as is. */
    fun merge(file: PersonalModelFile, events: List<LearningEvent>, limits: PersonalModelLimits, now: Long): PersonalModelFile {
        // If the phone's clock was set back to before the last erase, the marker would reject
        // everything from now on; forget it instead.
        val cutoff = if (now < file.clearedAtMillis) 0L else file.clearedAtMillis
        val accepted = events.filter { it.atMillis > cutoff && PersistencePolicy.accepts(it) }
        if (accepted.isEmpty()) {
            return if (cutoff == file.clearedAtMillis) file else file.copy(clearedAtMillis = cutoff)
        }

        val words = LinkedHashMap(file.words)
        val bigrams = LinkedHashMap(file.bigrams)
        val romanChoices = LinkedHashMap(file.romanChoices)
        for (event in accepted) {
            when (event) {
                is LearningEvent.WordUsed -> words[event.word] = bump(words[event.word], event.atMillis)
                is LearningEvent.BigramUsed -> bumpNested(bigrams, event.previous, event.word, event.atMillis)
                is LearningEvent.RomanChosen -> bumpNested(romanChoices, event.phoneticKey, event.word, event.atMillis)
            }
        }
        // Trim only when a limit is passed by a tenth, so a full model is not re-sorted on every write.
        return file.copy(
            clearedAtMillis = cutoff,
            words = trim(words, limits.maxWords, withSlack(limits.maxWords), limits, now),
            bigrams = trimNested(bigrams, limits.maxBigrams, withSlack(limits.maxBigrams), limits, now),
            romanChoices = trimNested(romanChoices, limits.maxRomanChoices, withSlack(limits.maxRomanChoices), limits, now),
        )
    }

    /**
     * Removes anything that must not be stored (a file written by an older version, or edited
     * by hand), repairs odd numbers and applies the limits exactly.
     */
    fun sanitize(file: PersonalModelFile, limits: PersonalModelLimits, now: Long): PersonalModelFile {
        val words = file.words.filterKeys(PersistencePolicy::isLearnableWord).mapValues { repair(it.value) }
        val bigrams = cleanNested(file.bigrams.filterKeys(PersistencePolicy::isLearnableWord))
        val romanChoices = cleanNested(file.romanChoices.filterKeys(PersistencePolicy::isValidPhoneticKey))
        val cleaned = PersonalModelFile(
            version = PERSONAL_MODEL_VERSION,
            clearedAtMillis = file.clearedAtMillis.coerceAtLeast(0),
            words = trim(words, limits.maxWords, limits.maxWords, limits, now),
            bigrams = trimNested(bigrams, limits.maxBigrams, limits.maxBigrams, limits, now),
            romanChoices = trimNested(romanChoices, limits.maxRomanChoices, limits.maxRomanChoices, limits, now),
        )
        return if (cleaned == file) file else cleaned
    }

    /** Removes one word everywhere: as a word, as either side of a word pair, as a Roman choice. */
    fun forget(file: PersonalModelFile, word: String): PersonalModelFile {
        val result = file.copy(
            words = file.words - word,
            bigrams = (file.bigrams - word).mapValues { it.value - word }.filterValues { it.isNotEmpty() },
            romanChoices = file.romanChoices.mapValues { it.value - word }.filterValues { it.isNotEmpty() },
        )
        return if (result == file) file else result
    }

    fun toSnapshot(file: PersonalModelFile): PersonalSnapshot = PersonalSnapshot(
        words = file.words.map { (word, stat) -> WordStat(word, stat.toUsage()) },
        bigrams = file.bigrams.flatMap { (previous, next) ->
            next.map { (word, stat) -> BigramStat(previous, word, stat.toUsage()) }
        },
        romanChoices = file.romanChoices.flatMap { (key, chosen) ->
            chosen.map { (word, stat) -> RomanChoiceStat(key, word, stat.toUsage()) }
        },
    )

    private fun StatFile.toUsage() = UsageStat(count, lastUsedMillis)

    private fun bump(old: StatFile?, atMillis: Long): StatFile =
        if (old == null) StatFile(1, atMillis)
        else StatFile((old.count + 1).coerceAtMost(MAX_COUNT), maxOf(old.lastUsedMillis, atMillis))

    private fun bumpNested(map: MutableMap<String, Map<String, StatFile>>, outer: String, inner: String, atMillis: Long) {
        val updated = LinkedHashMap(map[outer].orEmpty())
        updated[inner] = bump(updated[inner], atMillis)
        map[outer] = updated
    }

    private fun repair(stat: StatFile) = StatFile(stat.count.coerceIn(1, MAX_COUNT), stat.lastUsedMillis.coerceAtLeast(0))

    private fun cleanNested(map: Map<String, Map<String, StatFile>>): Map<String, Map<String, StatFile>> =
        map.mapValues { (_, inner) -> inner.filterKeys(PersistencePolicy::isLearnableWord).mapValues { repair(it.value) } }
            .filterValues { it.isNotEmpty() }

    private fun withSlack(max: Int): Int = max + max / 10

    /** The same fading score the suggestion engine uses: often and recently used ranks highest. */
    private fun score(stat: StatFile, limits: PersonalModelLimits, now: Long): Double {
        val age = (now - stat.lastUsedMillis).coerceAtLeast(0L)
        return stat.count * 0.5.pow(age.toDouble() / limits.halfLifeMillis)
    }

    private fun trim(map: Map<String, StatFile>, max: Int, trigger: Int, limits: PersonalModelLimits, now: Long): Map<String, StatFile> {
        if (map.size <= trigger) return map
        return map.entries
            .sortedWith(compareByDescending<Map.Entry<String, StatFile>> { score(it.value, limits, now) }.thenBy { it.key })
            .take(max)
            .associate { it.key to it.value }
    }

    private fun trimNested(
        map: Map<String, Map<String, StatFile>>,
        max: Int,
        trigger: Int,
        limits: PersonalModelLimits,
        now: Long,
    ): Map<String, Map<String, StatFile>> {
        if (map.values.sumOf { it.size } <= trigger) return map
        val kept = map.entries
            .flatMap { (outer, inner) -> inner.map { Triple(outer, it.key, it.value) } }
            .sortedWith(
                compareByDescending<Triple<String, String, StatFile>> { score(it.third, limits, now) }
                    .thenBy { it.first }
                    .thenBy { it.second },
            )
            .take(max)
        val result = LinkedHashMap<String, MutableMap<String, StatFile>>()
        for ((outer, inner, stat) in kept) result.getOrPut(outer) { LinkedHashMap() }[inner] = stat
        return result
    }
}

/**
 * [PersonalModelStore] kept in one app-private JSON file. Each write replaces the file in one
 * step, so a crash or a dead battery leaves either the old or the new model, never half of one.
 *
 * Nothing sensitive is written: every learning step is checked again here, and [load] removes
 * anything an older file may still hold.
 */
class FilePersonalModelStore internal constructor(
    private val store: DataStore<PersonalModelFile>,
    private val clock: () -> Long,
    private val limits: PersonalModelLimits,
) : PersonalModelStore {

    /** Number of learned words, for the settings screen. */
    val learnedWordCount: Flow<Int> = store.data
        .map { it.words.size }
        .catch { error -> if (error is IOException) emit(0) else throw error }
        .distinctUntilChanged()

    /**
     * Changes each time the learned data is erased. The keyboard clears its in-memory
     * [PersonalModel] when a new value arrives, so erasing takes effect at once.
     */
    val clearedAtMillis: Flow<Long> = store.data
        .map { it.clearedAtMillis }
        .catch { error -> if (error is IOException) emit(0L) else throw error }
        .distinctUntilChanged()

    /** Reads the model and cleans the file. A storage failure gives an empty model, not a crash. */
    override suspend fun load(): PersonalSnapshot {
        val file = try {
            store.updateData { PersonalModelOps.sanitize(it, limits, clock()) }
        } catch (e: IOException) {
            SafeLog.w(TAG, e) { "Cleaning the personal model failed; reading it as it is" }
            try {
                PersonalModelOps.sanitize(store.data.first(), limits, clock())
            } catch (e2: IOException) {
                SafeLog.w(TAG, e2) { "Reading the personal model failed; starting empty" }
                PersonalModelFile()
            }
        }
        return PersonalModelOps.toSnapshot(file)
    }

    override suspend fun apply(events: List<LearningEvent>) {
        if (events.isEmpty()) return
        store.updateData { PersonalModelOps.merge(it, events, limits, clock()) }
    }

    /** Erases every learned word, word pair and Roman choice. */
    override suspend fun clearAll() {
        store.updateData { PersonalModelFile(clearedAtMillis = clock()) }
    }

    /** Removes one word for good (long-press "remove suggestion"). */
    suspend fun forget(word: String) {
        store.updateData { PersonalModelOps.forget(it, word) }
    }

    private companion object {
        const val TAG = "PersonalModelStorage"
    }
}
