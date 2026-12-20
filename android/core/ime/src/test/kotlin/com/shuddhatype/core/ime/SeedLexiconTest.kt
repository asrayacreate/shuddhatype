package com.shuddhatype.core.ime

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.TextClassifier
import com.shuddhatype.core.gesture.GesturePoint
import com.shuddhatype.core.gesture.GlideDecoder
import com.shuddhatype.core.ime.layout.KeyAction
import com.shuddhatype.core.ime.layout.KeyFrames
import com.shuddhatype.core.ime.layout.LayoutRequest
import com.shuddhatype.core.ime.layout.Layouts
import com.shuddhatype.core.ime.lexicon.GlideWords
import com.shuddhatype.core.ime.lexicon.SeedLexicons
import com.shuddhatype.core.suggest.DefaultSuggestionEngine
import com.shuddhatype.core.suggest.LexiconEntry
import com.shuddhatype.core.suggest.LexiconParser
import com.shuddhatype.core.suggest.LexiconProvider
import com.shuddhatype.core.suggest.Lexicons
import com.shuddhatype.core.suggest.PersonalModel
import com.shuddhatype.core.suggest.ShortcutIndex
import com.shuddhatype.core.suggest.SuggestionRequest
import com.shuddhatype.core.transliteration.RomanToDevanagari
import java.io.File
import org.junit.Test

/** Checks the word lists shipped in the app, and the whole typing chain on top of them. */
class SeedLexiconTest {
    private fun read(asset: String): List<LexiconEntry> =
        File("src/main/assets/$asset").useLines(Charsets.UTF_8) { LexiconParser.parse(it) }

    private val nepali = read(SeedLexicons.NEPALI_ASSET)
    private val english = read(SeedLexicons.ENGLISH_ASSET)

    @Test
    fun `both lists are present clean and free of duplicates`() {
        assertThat(nepali.size).isAtLeast(400)
        assertThat(english.size).isAtLeast(300)
        assertThat(nepali.map { it.word }).containsNoDuplicates()
        assertThat(english.map { it.word }).containsNoDuplicates()
        (nepali + english).forEach { entry ->
            assertWithMessage(entry.word).that(entry.frequency).isGreaterThan(0)
            assertWithMessage(entry.word).that(TextClassifier.looksSensitive(entry.word)).isFalse()
        }
        nepali.forEach { entry ->
            val clean = entry.word.all { TextClassifier.isDevanagari(it) || it == '\u200C' || it == '\u200D' }
            assertWithMessage(entry.word).that(clean).isTrue()
            entry.romanAliases.forEach { alias -> assertWithMessage(alias).that(alias.all { it in 'a'..'z' }).isTrue() }
        }
        english.forEach { entry -> assertWithMessage(entry.word).that(entry.word.all { it in 'a'..'z' }).isTrue() }
    }

    @Test
    fun `everyday Roman spellings give the right Nepali word`() {
        val lexicon = Lexicons.nepali(nepali)
        val engine = DefaultSuggestionEngine(LexiconProvider { lexicon }, RomanToDevanagari(), PersonalModel(), ShortcutIndex())
        val expected = mapOf(
            "namaste" to "नमस्ते", "ramro" to "राम्रो", "dhanyabad" to "धन्यवाद", "nepal" to "नेपाल",
            "nepali" to "नेपाली", "tapai" to "तपाईं", "kathmandu" to "काठमाडौं", "xa" to "छ", "cha" to "छ",
            "chaina" to "छैन", "huncha" to "हुन्छ", "garchu" to "गर्छु", "ghar" to "घर", "sathi" to "साथी",
            "kasto" to "कस्तो", "hajur" to "हजुर", "aama" to "आमा", "bhai" to "भाइ", "didi" to "दिदी",
            "khana" to "खाना", "paisa" to "पैसा", "thik" to "ठीक", "kam" to "काम", "nam" to "नाम",
            "mero" to "मेरो", "hamro" to "हाम्रो", "kina" to "किन", "kaha" to "कहाँ", "aaja" to "आज",
            "bholi" to "भोलि", "subha" to "शुभ", "maya" to "माया", "dherai" to "धेरै",
        )
        val wrong = expected.filter { (roman, word) ->
            val request = SuggestionRequest(roman, null, InputLanguage.NEPALI_ROMAN, personalization = false, autoCorrect = true, shortcuts = false)
            engine.suggest(request).default?.text != word
        }
        assertWithMessage("Roman spellings that do not give the expected word").that(wrong).isEmpty()
    }

    @Test
    fun `glide words are spelt with plain Latin letters`() {
        val words = GlideWords.nepali(nepali) + GlideWords.english(english)
        assertThat(words).isNotEmpty()
        words.forEach { word -> assertWithMessage(word.output).that(word.spelling.all { it in 'a'..'z' }).isTrue() }
        assertThat(GlideWords.nepali(nepali).map { it.spelling to it.output }).containsAtLeast("namaste" to "नमस्ते", "xa" to "छ")
        assertThat(GlideWords.english(english).map { it.output }).contains("hello")
    }

    @Test
    fun `a glide across the real keys is read as the right word`() {
        val frames = KeyFrames.build(Layouts.build(LayoutRequest(InputLanguage.NEPALI_ROMAN)), 1080, 150, 12, 6)
        val geometry = frames.glideGeometry()!!
        fun path(word: String): List<GesturePoint> {
            val centres = word.map { letter ->
                frames.frames.single { (it.key.action as? KeyAction.Input)?.text == letter.toString() }
            }
            val points = ArrayList<GesturePoint>()
            var time = 0L
            centres.zipWithNext().forEach { (a, b) ->
                for (step in 0 until 8) {
                    val t = step / 8f
                    points += GesturePoint(a.centerX + (b.centerX - a.centerX) * t, a.centerY + (b.centerY - a.centerY) * t, time)
                    time += 8
                }
            }
            points += GesturePoint(centres.last().centerX, centres.last().centerY, time)
            return points
        }
        val nepaliDecoder = GlideDecoder(geometry, GlideWords.nepali(nepali))
        mapOf("namaste" to "नमस्ते", "ramro" to "राम्रो", "nepal" to "नेपाल", "dhanyabad" to "धन्यवाद").forEach { (roman, word) ->
            assertWithMessage(roman).that(nepaliDecoder.decode(path(roman)).firstOrNull()?.output).isEqualTo(word)
        }
        val englishDecoder = GlideDecoder(geometry, GlideWords.english(english))
        listOf("hello", "thanks", "keyboard").forEach { word ->
            assertWithMessage(word).that(englishDecoder.decode(path(word)).firstOrNull()?.output).isEqualTo(word)
        }
    }
}
