package com.shuddhatype.core.ime

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.ime.layout.Key
import com.shuddhatype.core.ime.layout.KeyAction
import com.shuddhatype.core.ime.layout.KeyFrames
import com.shuddhatype.core.ime.layout.KeyIcon
import com.shuddhatype.core.ime.layout.KeyboardLayout
import com.shuddhatype.core.ime.layout.Layer
import com.shuddhatype.core.ime.layout.LayoutRequest
import com.shuddhatype.core.ime.layout.Layouts
import com.shuddhatype.core.ime.privacy.EnterAction
import com.shuddhatype.core.ime.privacy.FieldKind
import org.junit.Test

class LayoutsTest {
    private fun inputs(layout: KeyboardLayout): List<String> =
        layout.keys.mapNotNull { (it.action as? KeyAction.Input)?.text }

    private fun count(layout: KeyboardLayout, action: KeyAction) = layout.keys.count { it.action == action }

    private val everyRequest: List<LayoutRequest> = buildList {
        for (language in InputLanguage.entries) {
            for (layer in Layer.entries) {
                for (shifted in listOf(false, true)) {
                    add(LayoutRequest(language, layer, shifted))
                    add(LayoutRequest(language, layer, shifted, numberRow = true, nepaliDigits = true, afterConsonant = true))
                }
            }
            for (kind in FieldKind.entries) add(LayoutRequest(language, fieldKind = kind, languageKey = false))
        }
    }

    @Test
    fun `no row is wider than the keyboard`() {
        everyRequest.forEach { request ->
            val layout = Layouts.build(request)
            layout.rows.forEach { row ->
                val width = row.keys.sumOf { it.weight.toDouble() }
                assertWithMessage("$request row ${row.keys.map(Key::label)}").that(width).isAtMost(layout.columns.toDouble() + 0.001)
            }
        }
    }

    @Test
    fun `every layout has exactly one enter and one backspace key`() {
        everyRequest.forEach { request ->
            val layout = Layouts.build(request)
            assertWithMessage("enter in $request").that(count(layout, KeyAction.Enter)).isEqualTo(1)
            assertWithMessage("backspace in $request").that(count(layout, KeyAction.Backspace)).isEqualTo(1)
            assertWithMessage("repeat in $request").that(layout.keys.single { it.action == KeyAction.Backspace }.repeatable).isTrue()
        }
    }

    @Test
    fun `every text layout has a space bar and a way to the other layers`() {
        everyRequest.filter { it.fieldKind !in NUMERIC_KINDS }.forEach { request ->
            val layout = Layouts.build(request)
            assertWithMessage("space in $request").that(count(layout, KeyAction.Space)).isEqualTo(1)
            val layers = layout.keys.mapNotNull { (it.action as? KeyAction.ShowLayer)?.layer }
            if (request.layer == Layer.LETTERS) {
                assertWithMessage("symbols from $request").that(layers).contains(Layer.SYMBOLS)
            } else {
                assertWithMessage("letters from $request").that(layers).contains(Layer.LETTERS)
            }
        }
    }

    @Test
    fun `QWERTY has all twenty six letters in both cases`() {
        val lower = inputs(Layouts.build(LayoutRequest(InputLanguage.ENGLISH)))
        val upper = inputs(Layouts.build(LayoutRequest(InputLanguage.ENGLISH, shifted = true)))
        assertThat(lower).containsAtLeastElementsIn(('a'..'z').map(Char::toString))
        assertThat(upper).containsAtLeastElementsIn(('A'..'Z').map(Char::toString))
    }

    private fun key(layout: KeyboardLayout, text: String): Key = layout.keys.single { (it.action as? KeyAction.Input)?.text == text }

    private fun held(key: Key): String? = (key.longPress as? KeyAction.Input)?.text

    @Test
    fun `holding a letter types the symbol shown in its corner`() {
        val expected = mapOf("qwertyuiop" to "@#\$_&-+()/", "asdfghjkl" to "*\"':;!?~=", "zxcvbnm" to "%\\|<>[]")
        for (language in listOf(InputLanguage.NEPALI_ROMAN, InputLanguage.ENGLISH)) {
            for (shifted in listOf(false, true)) {
                val layout = Layouts.build(LayoutRequest(language, shifted = shifted, numberRow = true))
                expected.forEach { (letters, symbols) ->
                    letters.forEachIndexed { index, letter ->
                        val typed = if (shifted) letter.uppercaseChar().toString() else letter.toString()
                        val symbol = symbols[index].toString()
                        assertWithMessage("$language $typed").that(key(layout, typed).hint).isEqualTo(symbol)
                        assertWithMessage("$language $typed").that(held(key(layout, typed))).isEqualTo(symbol)
                    }
                }
            }
        }
    }

    @Test
    fun `a digit key gives the same digit in the other script when it is held`() {
        val latinFirst = Layouts.build(LayoutRequest(InputLanguage.NEPALI_ROMAN, numberRow = true))
        "1234567890".zip("१२३४५६७८९०").forEach { (latin, nepali) ->
            assertThat(key(latinFirst, latin.toString()).hint).isEqualTo(nepali.toString())
            assertThat(held(key(latinFirst, latin.toString()))).isEqualTo(nepali.toString())
        }
        val nepaliFirst = Layouts.build(LayoutRequest(InputLanguage.NEPALI_ROMAN, numberRow = true, nepaliDigits = true))
        "1234567890".zip("१२३४५६७८९०").forEach { (latin, nepali) ->
            assertThat(held(key(nepaliFirst, nepali.toString()))).isEqualTo(latin.toString())
        }
        val symbols = Layouts.build(LayoutRequest(InputLanguage.NEPALI_DEVANAGARI, layer = Layer.SYMBOLS, nepaliDigits = true))
        assertThat(held(key(symbols, "५"))).isEqualTo("5")
    }

    @Test
    fun `fields that must stay Latin have nothing on a hold of the digits`() {
        for (kind in listOf(FieldKind.PASSWORD, FieldKind.EMAIL, FieldKind.URI)) {
            val layout = Layouts.build(LayoutRequest(InputLanguage.ENGLISH, fieldKind = kind, numberRow = true, nepaliDigits = true))
            "1234567890".forEach { digit ->
                assertWithMessage("$kind $digit").that(key(layout, digit.toString()).longPress).isNull()
                assertWithMessage("$kind $digit").that(key(layout, digit.toString()).hint).isNull()
            }
        }
    }

    @Test
    fun `the bottom row is mode then 123 then space then the sentence mark then enter`() {
        val row = Layouts.build(LayoutRequest(InputLanguage.NEPALI_ROMAN, numberRow = true)).rows.last().keys
        assertThat(row.map { it.action }).containsExactly(
            KeyAction.NextLanguage,
            KeyAction.ShowLayer(Layer.SYMBOLS),
            KeyAction.Space,
            KeyAction.Input("।"),
            KeyAction.Enter,
        ).inOrder()
        assertThat(row[1].label).isEqualTo("123")
        assertThat(row[3].hint).isEqualTo(",")
        assertThat(held(row[3])).isEqualTo(",")
        assertThat(row.maxByOrNull { it.weight }!!.weight).isLessThan(1.2f)
        assertThat(row.single { it.stretch }.action).isEqualTo(KeyAction.Space)
    }

    @Test
    fun `the mode key shows the mode in use`() {
        fun label(language: InputLanguage) =
            Layouts.build(LayoutRequest(language)).keys.single { it.action == KeyAction.NextLanguage }.label
        assertThat(label(InputLanguage.NEPALI_ROMAN)).isEqualTo("\uD83C\uDDF3\uD83C\uDDF5")
        assertThat(label(InputLanguage.ENGLISH)).isEqualTo("EN")
        assertThat(label(InputLanguage.NEPALI_DEVANAGARI)).isEqualTo("दे")
    }

    @Test
    fun `the symbols page has the sentence mark the letters do not`() {
        fun mark(language: InputLanguage, layer: Layer, purnaBiram: Boolean = true) =
            inputs(Layouts.build(LayoutRequest(language, layer, purnaBiram = purnaBiram))).last()
        assertThat(mark(InputLanguage.NEPALI_ROMAN, Layer.SYMBOLS)).isEqualTo(".")
        assertThat(mark(InputLanguage.NEPALI_ROMAN, Layer.SYMBOLS, purnaBiram = false)).isEqualTo("।")
        assertThat(mark(InputLanguage.ENGLISH, Layer.SYMBOLS)).isEqualTo(".")
        assertThat(mark(InputLanguage.ENGLISH, Layer.LETTERS)).isEqualTo(".")
    }

    @Test
    fun `the rupee sign is on the symbols page`() {
        val symbols = Layouts.build(LayoutRequest(InputLanguage.NEPALI_ROMAN, layer = Layer.SYMBOLS))
        assertThat(held(key(symbols, "$"))).isEqualTo("रु")
        assertThat(inputs(Layouts.build(LayoutRequest(InputLanguage.NEPALI_ROMAN, layer = Layer.SYMBOLS_MORE)))).contains("रु")
    }

    @Test
    fun `the Devanagari layout reaches every consonant vowel and vowel sign`() {
        val base = inputs(Layouts.build(LayoutRequest(InputLanguage.NEPALI_DEVANAGARI)))
        val afterConsonant = inputs(Layouts.build(LayoutRequest(InputLanguage.NEPALI_DEVANAGARI, afterConsonant = true)))
        val shifted = inputs(Layouts.build(LayoutRequest(InputLanguage.NEPALI_DEVANAGARI, shifted = true)))
        val all = base + afterConsonant + shifted

        val consonants = "कखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसह".map(Char::toString)
        assertThat(all).containsAtLeastElementsIn(consonants)
        assertThat(base).containsAtLeastElementsIn("अआइईउऊएऐओऔ".map(Char::toString))
        assertThat(afterConsonant).containsAtLeastElementsIn("ािीुूेैोौ्ं".map(Char::toString))
        assertThat(all).containsAtLeast("ँ", "ः", "ृ", "ऋ", "क्ष", "त्र", "ज्ञ", "श्र", "ॐ")
        assertThat(shifted).containsAtLeastElementsIn("०१२३४५६७८९".map(Char::toString))
    }

    @Test
    fun `a vowel sign is drawn on a dotted circle so it can be read`() {
        val layout = Layouts.build(LayoutRequest(InputLanguage.NEPALI_DEVANAGARI, afterConsonant = true))
        val aaSign = layout.keys.single { (it.action as? KeyAction.Input)?.text == "ा" }
        assertThat(aaSign.label).isEqualTo(Layouts.DOTTED_CIRCLE + "ा")
    }

    @Test
    fun `Nepali modes end a sentence with a purna biram and English with a full stop`() {
        fun sentenceKey(request: LayoutRequest) = inputs(Layouts.build(request)).last()
        assertThat(sentenceKey(LayoutRequest(InputLanguage.NEPALI_ROMAN))).isEqualTo("।")
        assertThat(sentenceKey(LayoutRequest(InputLanguage.NEPALI_DEVANAGARI))).isEqualTo("।")
        assertThat(sentenceKey(LayoutRequest(InputLanguage.NEPALI_ROMAN, purnaBiram = false))).isEqualTo(".")
        assertThat(sentenceKey(LayoutRequest(InputLanguage.ENGLISH))).isEqualTo(".")
    }

    @Test
    fun `Nepali digits are used only where the user asked for them`() {
        val nepali = inputs(Layouts.build(LayoutRequest(InputLanguage.NEPALI_ROMAN, numberRow = true, nepaliDigits = true)))
        assertThat(nepali).containsAtLeastElementsIn("१२३४५६७८९०".map(Char::toString))
        val english = inputs(Layouts.build(LayoutRequest(InputLanguage.ENGLISH, numberRow = true, nepaliDigits = true)))
        assertThat(english).containsAtLeastElementsIn("1234567890".map(Char::toString))
        assertThat(english).containsNoneIn("१२३४५६७८९०".map(Char::toString))
    }

    @Test
    fun `number phone and date fields always type plain digits`() {
        NUMERIC_KINDS.forEach { kind ->
            val layout = Layouts.build(LayoutRequest(InputLanguage.NEPALI_DEVANAGARI, fieldKind = kind, nepaliDigits = true))
            assertWithMessage("$kind").that(inputs(layout)).containsAtLeastElementsIn("0123456789".map(Char::toString))
            assertWithMessage("$kind").that(layout.columns).isEqualTo(Layouts.PAD_COLUMNS)
            assertWithMessage("$kind").that(inputs(layout).none { it.any { c -> c.isLetter() } }).isTrue()
        }
        assertThat(inputs(Layouts.build(LayoutRequest(InputLanguage.ENGLISH, fieldKind = FieldKind.PHONE)))).containsAtLeast("+", "*", "#")
        assertThat(inputs(Layouts.build(LayoutRequest(InputLanguage.ENGLISH, fieldKind = FieldKind.DATETIME)))).containsAtLeast("/", ":")
    }

    @Test
    fun `e-mail and web address fields put their own key beside the space bar`() {
        fun beforeSpace(kind: FieldKind): KeyAction {
            val row = Layouts.build(LayoutRequest(InputLanguage.ENGLISH, fieldKind = kind)).rows.last().keys
            return row[row.indexOfFirst { it.action == KeyAction.Space } - 1].action
        }
        assertThat(beforeSpace(FieldKind.EMAIL)).isEqualTo(KeyAction.Input("@"))
        assertThat(beforeSpace(FieldKind.URI)).isEqualTo(KeyAction.Input("/"))
        assertThat(beforeSpace(FieldKind.TEXT)).isEqualTo(KeyAction.ShowLayer(Layer.SYMBOLS))
    }

    @Test
    fun `the language key is left out when there is nothing to switch to`() {
        val with = Layouts.build(LayoutRequest(InputLanguage.ENGLISH))
        val without = Layouts.build(LayoutRequest(InputLanguage.ENGLISH, languageKey = false))
        assertThat(count(with, KeyAction.NextLanguage)).isEqualTo(1)
        assertThat(count(without, KeyAction.NextLanguage)).isEqualTo(0)
    }

    @Test
    fun `the enter key shows what it will do`() {
        fun icon(action: EnterAction) =
            Layouts.build(LayoutRequest(InputLanguage.ENGLISH, enter = action)).keys.single { it.action == KeyAction.Enter }.icon
        assertThat(icon(EnterAction.NEWLINE)).isEqualTo(KeyIcon.ENTER)
        assertThat(icon(EnterAction.SEARCH)).isEqualTo(KeyIcon.SEARCH)
        assertThat(icon(EnterAction.DONE)).isEqualTo(KeyIcon.DONE)
        assertThat(icon(EnterAction.SEND)).isEqualTo(KeyIcon.GO)
    }

    // ---- Key frames ------------------------------------------------------------------------

    private fun frames(request: LayoutRequest, width: Int = 1000) =
        KeyFrames.build(Layouts.build(request), width, rowHeightPx = 100, verticalPaddingPx = 10, horizontalPaddingPx = 0)

    @Test
    fun `keys fill each row and never overlap`() {
        everyRequest.forEach { request ->
            val frames = frames(request)
            frames.frames.groupBy { it.top }.values.forEach { row ->
                row.zipWithNext().forEach { (a, b) -> assertWithMessage("$request").that(b.left).isWithin(0.01f).of(a.right) }
                assertWithMessage("$request").that(row.first().left).isAtLeast(-0.01f)
                assertWithMessage("$request").that(row.last().right).isAtMost(1000.01f)
            }
        }
    }

    @Test
    fun `the space bar takes the room the other keys leave`() {
        val frames = frames(LayoutRequest(InputLanguage.ENGLISH))
        val row = frames.frames.filter { it.top == frames.frames.last().top }
        assertThat(row.first().left).isWithin(0.01f).of(0f)
        assertThat(row.last().right).isWithin(0.01f).of(1000f)
        val space = row.single { it.key.action == KeyAction.Space }
        // Mode 1.05 + 123 1.05 + mark 0.85 + enter 1.1 leave 5.95 of the ten key widths.
        assertThat(space.width).isWithin(0.5f).of(595f)
    }

    @Test
    fun `the middle letter row is centred`() {
        val frames = frames(LayoutRequest(InputLanguage.ENGLISH))
        val a = frames.frames.single { (it.key.action as? KeyAction.Input)?.text == "a" }
        val l = frames.frames.single { (it.key.action as? KeyAction.Input)?.text == "l" }
        assertThat(a.left).isWithin(0.01f).of(50f)
        assertThat(l.right).isWithin(0.01f).of(950f)
    }

    @Test
    fun `a touch finds its key and a touch in a side margin finds the nearest one`() {
        val frames = frames(LayoutRequest(InputLanguage.ENGLISH))
        frames.frames.forEach { frame ->
            assertThat(frames.keyAt(frame.centerX, frame.centerY)).isEqualTo(frame)
        }
        val a = frames.frames.single { (it.key.action as? KeyAction.Input)?.text == "a" }
        assertThat(frames.keyAt(5f, a.centerY)).isEqualTo(a)
        assertThat(frames.keyAt(500f, -40f)?.top).isEqualTo(frames.frames.first().top)
        assertThat(frames.keyAt(500f, 5000f)?.key?.action).isEqualTo(KeyAction.Space)
    }

    @Test
    fun `the measured height is the height the keys use`() {
        everyRequest.forEach { request ->
            val layout = Layouts.build(request)
            val frames = KeyFrames.build(layout, 1000, 100, 10, 0)
            assertWithMessage("$request").that(frames.heightPx).isEqualTo(KeyFrames.heightOf(layout, 100, 10))
            assertWithMessage("$request").that(frames.frames.maxOf { it.bottom }).isAtMost(frames.heightPx.toFloat())
        }
    }

    @Test
    fun `glide typing gets the centre of every Latin letter and nothing on other layouts`() {
        val geometry = frames(LayoutRequest(InputLanguage.NEPALI_ROMAN, numberRow = true)).glideGeometry()
        assertThat(geometry).isNotNull()
        assertThat(frames(LayoutRequest(InputLanguage.ENGLISH, shifted = true)).glideGeometry()).isNotNull()
        assertThat(frames(LayoutRequest(InputLanguage.NEPALI_DEVANAGARI)).glideGeometry()).isNull()
        assertThat(frames(LayoutRequest(InputLanguage.ENGLISH, layer = Layer.SYMBOLS)).glideGeometry()).isNull()
        assertThat(frames(LayoutRequest(InputLanguage.ENGLISH, fieldKind = FieldKind.PHONE)).glideGeometry()).isNull()
    }

    private companion object {
        val NUMERIC_KINDS = listOf(FieldKind.NUMBER, FieldKind.NUMBER_PASSWORD, FieldKind.PHONE, FieldKind.DATETIME)
    }
}
