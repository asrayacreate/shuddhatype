package com.shuddhatype.core.gesture

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GlideDecoderTest {

    /** QWERTY with 1x1 keys; the middle and bottom rows are offset like a phone keyboard. */
    private val geometry = KeyboardGeometry(
        buildList {
            "qwertyuiop".forEachIndexed { i, c -> add(KeyAnchor(c, i + 0.5f, 0.5f)) }
            "asdfghjkl".forEachIndexed { i, c -> add(KeyAnchor(c, i + 1.0f, 1.5f)) }
            "zxcvbnm".forEachIndexed { i, c -> add(KeyAnchor(c, i + 1.5f, 2.5f)) }
        },
        keyWidth = 1f,
        keyHeight = 1f,
    )

    private val decoder = GlideDecoder(
        geometry,
        listOf(
            GlideWord("hello", "hello", 3_000),
            GlideWord("help", "help", 2_500),
            GlideWord("hell", "hell", 1_000),
            GlideWord("jello", "jello", 50),
            GlideWord("world", "world", 2_000),
            GlideWord("word", "word", 2_200),
            GlideWord("yellow", "yellow", 600),
            GlideWord("राम्रो", "ramro", 700),
            GlideWord("नमस्ते", "namaste", 800),
        ),
    )

    /** A finger path through the keys of [word], with a small deterministic wobble. */
    private fun swipe(word: String, perSegment: Int = 8): List<GesturePoint> {
        val anchors = word.map { geometry.anchor(it)!! }
        val points = ArrayList<GesturePoint>()
        var t = 0L
        for (i in 0 until anchors.size - 1) {
            val a = anchors[i]
            val b = anchors[i + 1]
            for (s in 0 until perSegment) {
                val f = s.toFloat() / perSegment
                val wobble = if ((points.size % 3) == 0) 0.12f else -0.08f
                points += GesturePoint(a.x + (b.x - a.x) * f + wobble, a.y + (b.y - a.y) * f - wobble, t)
                t += 8
            }
        }
        val end = anchors.last()
        points += GesturePoint(end.x + 0.05f, end.y - 0.05f, t)
        return points
    }

    @Test fun decodesEnglishWords() {
        assertThat(decoder.decode(swipe("hello")).first().output).isEqualTo("hello")
        assertThat(decoder.decode(swipe("help")).first().output).isEqualTo("help")
        assertThat(decoder.decode(swipe("world")).first().output).isEqualTo("world")
        assertThat(decoder.decode(swipe("word")).first().output).isEqualTo("word")
    }

    @Test fun decodesRomanNepaliToDevanagariOutput() {
        assertThat(decoder.decode(swipe("ramro")).first().output).isEqualTo("राम्रो")
        assertThat(decoder.decode(swipe("namaste")).first().output).isEqualTo("नमस्ते")
    }

    @Test fun wordWhoseKeysWereSkippedIsRejected() {
        val outputs = decoder.decode(swipe("word"), limit = 10).map { it.output }
        assertThat(outputs).doesNotContain("world")
    }

    @Test fun tapIsNotAGlide() {
        val tap = listOf(GesturePoint(5.5f, 1.5f, 0), GesturePoint(5.6f, 1.55f, 30))
        assertThat(decoder.decode(tap)).isEmpty()
    }

    @Test fun wordsWithKeysOffTheLayoutAreIgnored() {
        val d = GlideDecoder(geometry, listOf(GlideWord("ok", "ok", 1), GlideWord("x1", "x1", 1), GlideWord("é", "é", 1)))
        assertThat(d.templateCount).isEqualTo(1)
    }
}
