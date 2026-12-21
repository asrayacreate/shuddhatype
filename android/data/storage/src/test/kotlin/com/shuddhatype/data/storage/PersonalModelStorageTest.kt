package com.shuddhatype.data.storage

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.suggest.BigramStat
import com.shuddhatype.core.suggest.LearningEvent.BigramUsed
import com.shuddhatype.core.suggest.LearningEvent.RomanChosen
import com.shuddhatype.core.suggest.LearningEvent.WordUsed
import com.shuddhatype.core.suggest.PersonalSnapshot
import com.shuddhatype.core.suggest.RomanChoiceStat
import com.shuddhatype.core.suggest.UsageStat
import com.shuddhatype.core.suggest.WordStat
import com.shuddhatype.data.storage.ShuddhaStorage.Companion.PERSONAL_MODEL_FILE
import kotlinx.coroutines.flow.first
import org.junit.Test

class PersonalModelStorageTest : StorageTestBase() {

    private val sensitiveWords = listOf(
        "482913", "9801234567", "ram@example.com", "https://example.com/a", "www.example.com", "ab12cd34",
    )

    private fun PersonalSnapshot.wordList() = words.map { it.word }

    @Test
    fun `a new storage has an empty model`() = storageTest {
        assertThat(open().personalModel.load()).isEqualTo(PersonalSnapshot())
    }

    @Test
    fun `learning steps are added up`() = storageTest {
        val store = open().personalModel
        store.apply(
            listOf(
                WordUsed("नमस्ते", 1_100),
                WordUsed("नमस्ते", 1_300),
                WordUsed("साथी", 1_200),
                BigramUsed("नमस्ते", "साथी", 1_200),
                RomanChosen("namaste", "नमस्ते", 1_100),
            ),
        )
        store.apply(listOf(WordUsed("नमस्ते", 1_250), BigramUsed("नमस्ते", "साथी", 1_400)))

        val model = store.load()
        assertThat(model.words).containsExactly(
            WordStat("नमस्ते", UsageStat(3, 1_300)),
            WordStat("साथी", UsageStat(1, 1_200)),
        )
        assertThat(model.bigrams).containsExactly(BigramStat("नमस्ते", "साथी", UsageStat(2, 1_400)))
        assertThat(model.romanChoices).containsExactly(RomanChoiceStat("namaste", "नमस्ते", UsageStat(1, 1_100)))
    }

    @Test
    fun `learned words are still there after a restart`() = storageTest {
        open().personalModel.apply(listOf(WordUsed("राम्रो", 1_100), BigramUsed("धेरै", "राम्रो", 1_100)))
        val model = open().personalModel.load()
        assertThat(model.wordList()).containsExactly("राम्रो")
        assertThat(model.bigrams).containsExactly(BigramStat("धेरै", "राम्रो", UsageStat(1, 1_100)))
    }

    @Test
    fun `codes, e-mail addresses and links are never written`() = storageTest {
        val store = open().personalModel
        store.apply(sensitiveWords.map { WordUsed(it, 1_100) } + WordUsed("राम्रो", 1_100))

        assertThat(store.load().wordList()).containsExactly("राम्रो")
        val onDisk = raw(PERSONAL_MODEL_FILE)
        assertThat(onDisk).contains("राम्रो")
        for (secret in sensitiveWords) assertThat(onDisk).doesNotContain(secret)
    }

    @Test
    fun `a word pair or Roman choice with one sensitive side is dropped whole`() = storageTest {
        val store = open().personalModel
        store.apply(
            listOf(
                WordUsed("मेरो", 1_100),
                BigramUsed("मेरो", "482913", 1_100),
                BigramUsed("482913", "हो", 1_100),
                RomanChosen("namaste", "ram@example.com", 1_100),
                RomanChosen("not a key!", "नमस्ते", 1_100),
                RomanChosen("", "नमस्ते", 1_100),
            ),
        )
        val model = store.load()
        assertThat(model.wordList()).containsExactly("मेरो")
        assertThat(model.bigrams).isEmpty()
        assertThat(model.romanChoices).isEmpty()
        val onDisk = raw(PERSONAL_MODEL_FILE)
        for (secret in listOf("482913", "example.com", "not a key")) assertThat(onDisk).doesNotContain(secret)
    }

    @Test
    fun `a batch with nothing that may be stored does not touch the disk`() = storageTest {
        val store = open().personalModel
        store.apply(sensitiveWords.map { WordUsed(it, 1_100) })
        store.apply(emptyList())
        assertThat(file(PERSONAL_MODEL_FILE).exists()).isFalse()
    }

    @Test
    fun `loading removes sensitive entries left in an older file`() = storageTest {
        writeRaw(
            PERSONAL_MODEL_FILE,
            """
            {"version":1,
             "words":{"नमस्ते":{"c":2,"t":10},"ram@example.com":{"c":3,"t":10},"482913":{"c":1,"t":10}},
             "bigrams":{"नमस्ते":{"साथी":{"c":1,"t":10},"9801234567":{"c":1,"t":10}},
                        "https://example.com":{"हो":{"c":1,"t":10}}},
             "romanChoices":{"namaste":{"नमस्ते":{"c":1,"t":10}},"NOT-A-KEY":{"नमस्ते":{"c":1,"t":10}}}}
            """.trimIndent(),
        )
        val model = open().personalModel.load()

        assertThat(model.wordList()).containsExactly("नमस्ते")
        assertThat(model.bigrams).containsExactly(BigramStat("नमस्ते", "साथी", UsageStat(1, 10)))
        assertThat(model.romanChoices).containsExactly(RomanChoiceStat("namaste", "नमस्ते", UsageStat(1, 10)))
        val onDisk = raw(PERSONAL_MODEL_FILE)
        for (secret in listOf("example.com", "482913", "9801234567", "NOT-A-KEY")) assertThat(onDisk).doesNotContain(secret)
    }

    @Test
    fun `odd numbers in a file are repaired`() = storageTest {
        writeRaw(PERSONAL_MODEL_FILE, """{"words":{"नमस्ते":{"c":-5,"t":-1},"साथी":{"c":2000000000,"t":7}}}""")
        assertThat(open().personalModel.load().words).containsExactly(
            WordStat("नमस्ते", UsageStat(1, 0)),
            WordStat("साथी", UsageStat(PersonalModelOps.MAX_COUNT, 7)),
        )
    }

    @Test
    fun `erasing removes every learned word from the disk`() = storageTest {
        val store = open().personalModel
        store.apply(listOf(WordUsed("गोप्यशब्द", 900), BigramUsed("मेरो", "गोप्यशब्द", 900), RomanChosen("gopya", "गोप्यशब्द", 900)))
        assertThat(raw(PERSONAL_MODEL_FILE)).contains("गोप्यशब्द")

        store.clearAll()

        assertThat(store.load()).isEqualTo(PersonalSnapshot())
        assertThat(raw(PERSONAL_MODEL_FILE)).doesNotContain("गोप्यशब्द")
        assertThat(open().personalModel.load()).isEqualTo(PersonalSnapshot())
    }

    @Test
    fun `learning recorded before an erase cannot come back afterwards`() = storageTest {
        val store = open().personalModel
        now = 5_000
        store.apply(listOf(WordUsed("पुरानो", 4_000)))
        store.clearAll()

        // A batch that was still waiting when the user tapped "erase" is written late.
        store.apply(listOf(WordUsed("ढिलो", 4_500), WordUsed("ठीकत्यहीबेला", 5_000)))
        assertThat(store.load()).isEqualTo(PersonalSnapshot())

        now = 6_000
        store.apply(listOf(WordUsed("नयाँ", 6_000)))
        assertThat(store.load().wordList()).containsExactly("नयाँ")
    }

    @Test
    fun `a clock set back after an erase does not stop learning`() = storageTest {
        val store = open().personalModel
        now = 5_000
        store.clearAll()

        now = 2_000
        store.apply(listOf(WordUsed("नयाँ", 2_100)))
        assertThat(store.load().wordList()).containsExactly("नयाँ")
    }

    @Test
    fun `forgetting a word removes it everywhere`() = storageTest {
        val store = open().personalModel
        store.apply(
            listOf(
                WordUsed("राम्रो", 1_100),
                WordUsed("छ", 1_100).copy(word = "छन्"),
                BigramUsed("राम्रो", "छन्", 1_100),
                BigramUsed("धेरै", "राम्रो", 1_100),
                BigramUsed("धेरै", "छन्", 1_100),
                RomanChosen("ramro", "राम्रो", 1_100),
            ),
        )
        store.forget("राम्रो")

        val model = store.load()
        assertThat(model.wordList()).containsExactly("छन्")
        assertThat(model.bigrams).containsExactly(BigramStat("धेरै", "छन्", UsageStat(1, 1_100)))
        assertThat(model.romanChoices).isEmpty()
        assertThat(raw(PERSONAL_MODEL_FILE)).doesNotContain("राम्रो")
    }

    @Test
    fun `the most used words are kept when the limit is passed`() = storageTest {
        val names = ('a'..'t').map { "$it$it$it" } // 20 words
        val store = open(PersonalModelLimits(maxWords = 10)).personalModel
        // Word number i is used i+1 times, all at the same moment.
        store.apply(names.flatMapIndexed { index, name -> List(index + 1) { WordUsed(name, 1_100) } })
        assertThat(store.load().wordList()).containsExactlyElementsIn(names.takeLast(10))
    }

    @Test
    fun `with equal use the most recent items are kept`() = storageTest {
        val day = 24L * 60 * 60 * 1000
        now = 100 * day
        val limits = PersonalModelLimits(maxWords = 1, maxBigrams = 1, maxRomanChoices = 1)
        val store = open(limits).personalModel
        store.apply(
            listOf(
                WordUsed("पुरानो", 1 * day),
                WordUsed("नयाँ", 99 * day),
                BigramUsed("धेरै", "पुरानो", 1 * day),
                BigramUsed("धेरै", "नयाँ", 99 * day),
                RomanChosen("purano", "पुरानो", 1 * day),
                RomanChosen("naya", "नयाँ", 99 * day),
            ),
        )
        val model = store.load()
        assertThat(model.wordList()).containsExactly("नयाँ")
        assertThat(model.bigrams.map { it.word }).containsExactly("नयाँ")
        assertThat(model.romanChoices.map { it.word }).containsExactly("नयाँ")
    }

    @Test
    fun `loading applies the limits to an older, larger file`() = storageTest {
        val words = ('a'..'l').joinToString(",") { "\"$it$it$it\":{\"c\":1,\"t\":10}" } // 12 words
        writeRaw(PERSONAL_MODEL_FILE, "{\"words\":{$words}}")
        assertThat(open(PersonalModelLimits(maxWords = 10)).personalModel.load().words).hasSize(10)
    }

    @Test
    fun `a damaged file gives an empty model and learning works again`() = storageTest {
        writeRaw(PERSONAL_MODEL_FILE, "\u0000\u0001 not json at all")
        val store = open().personalModel
        assertThat(store.load()).isEqualTo(PersonalSnapshot())

        store.apply(listOf(WordUsed("नमस्ते", 1_100)))
        assertThat(open().personalModel.load().wordList()).containsExactly("नमस्ते")
    }

    @Test
    fun `the word count and the erase marker can be observed`() = storageTest {
        val store = open().personalModel
        assertThat(store.learnedWordCount.first()).isEqualTo(0)
        assertThat(store.clearedAtMillis.first()).isEqualTo(0)

        store.apply(listOf(WordUsed("नमस्ते", 1_100), WordUsed("साथी", 1_100)))
        assertThat(store.learnedWordCount.first()).isEqualTo(2)

        now = 7_000
        store.clearAll()
        assertThat(store.learnedWordCount.first()).isEqualTo(0)
        assertThat(store.clearedAtMillis.first()).isEqualTo(7_000)
    }
}
