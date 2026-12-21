package com.shuddhatype.core.ime

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.TextClassifier
import com.shuddhatype.core.ime.emoji.EmojiCatalog
import com.shuddhatype.core.ime.emoji.EmojiTab
import com.shuddhatype.core.ime.layout.KeyAction
import com.shuddhatype.core.ime.layout.Layer
import com.shuddhatype.core.ime.layout.LayoutRequest
import com.shuddhatype.core.ime.layout.Layouts
import org.junit.Test

/** The emoji pad: what it lists, how it is opened, and what a picked emoji does to the text. */
class EmojiPadTest {

    private fun Rig.openPad(): Rig = apply { controller.onKey(KeyAction.Emoji) }

    private fun Rig.closePad(): Rig = apply { controller.onKey(KeyAction.ShowLayer(Layer.LETTERS)) }

    // ---- The lists -------------------------------------------------------------------------

    @Test
    fun `six groups, each a list of real emoji with none listed twice`() {
        assertThat(EmojiCatalog.GROUPS).hasSize(6)
        for (group in EmojiCatalog.GROUPS) {
            assertWithMessage(group.icon).that(group.emoji).containsNoDuplicates()
            assertWithMessage(group.icon).that(group.emoji).contains(group.icon)
            for (emoji in group.emoji) assertWithMessage(emoji).that(TextClassifier.isEmoji(emoji)).isTrue()
        }
        assertThat(EmojiCatalog.GROUPS.flatMap { it.emoji }).containsNoDuplicates()
        assertThat(EmojiCatalog.GROUPS.first().emoji.first()).isEqualTo("😀")
        assertThat(EmojiCatalog.GROUPS.flatMap { it.emoji }).containsAtLeast("🙏", "🇳🇵", "🕉️", "🛕", "🏔️")
    }

    @Test
    fun `the tabs are the word stickers, the recents and then the six groups, each with its own picture`() {
        assertThat(EmojiCatalog.TABS.take(2)).containsExactly(EmojiTab.Stickers, EmojiTab.Recent).inOrder()
        assertThat(EmojiCatalog.TABS).hasSize(8)
        assertThat(EmojiCatalog.TABS).containsNoDuplicates()
        assertThat(EmojiCatalog.TABS.map(EmojiCatalog::iconOf)).containsExactly("✍️", "🕐", "😀", "🙏", "🌸", "🍎", "🏠", "✅").inOrder()
    }

    @Test
    fun `the pad opens on the faces when nothing was used yet, and on the recents after that`() {
        assertThat(EmojiCatalog.openingTab(emptyList())).isEqualTo(EmojiTab.Group(0))
        assertThat(EmojiCatalog.openingTab(listOf("🙏"))).isEqualTo(EmojiTab.Recent)
        assertThat(EmojiCatalog.emojiOf(EmojiTab.Recent, listOf("🙏", "😀"))).containsExactly("🙏", "😀").inOrder()
        assertThat(EmojiCatalog.emojiOf(EmojiTab.Group(2), listOf("🙏"))).contains("🌸")
    }

    // ---- The key ---------------------------------------------------------------------------

    @Test
    fun `holding the 123 key opens the pad, in every typing mode`() {
        for (language in InputLanguage.entries) {
            val row = Layouts.build(LayoutRequest(language, emojiKey = true)).rows.last().keys
            val key = row.single { it.action == KeyAction.ShowLayer(Layer.SYMBOLS) }
            assertWithMessage("$language").that(key.longPress).isEqualTo(KeyAction.Emoji)
            assertWithMessage("$language").that(key.hint).isEqualTo(Layouts.EMOJI_HINT)
        }
    }

    @Test
    fun `the key back to the letters opens the pad too when held`() {
        for (layer in listOf(Layer.SYMBOLS, Layer.SYMBOLS_MORE)) {
            val row = Layouts.build(LayoutRequest(InputLanguage.NEPALI_ROMAN, layer, emojiKey = true)).rows.last().keys
            assertThat(row.first().action).isEqualTo(KeyAction.ShowLayer(Layer.LETTERS))
            assertThat(row.first().longPress).isEqualTo(KeyAction.Emoji)
        }
    }

    @Test
    fun `without the emoji key nothing on the keyboard opens the pad`() {
        for (language in InputLanguage.entries) {
            for (layer in Layer.entries) {
                val keys = Layouts.build(LayoutRequest(language, layer)).keys
                assertThat(keys.none { it.longPress == KeyAction.Emoji || it.action == KeyAction.Emoji }).isTrue()
                assertThat(keys.none { it.hint == Layouts.EMOJI_HINT }).isTrue()
            }
        }
    }

    @Test
    fun `ordinary text fields have the emoji key`() {
        for (field in listOf(Fields.TEXT, Fields.SEARCH, Fields.NO_SUGGESTIONS, Fields.PRIVATE_TAB, Fields.LATIN_WANTED)) {
            assertWithMessage("$field").that(Rig().start(field).state.layout.emojiKey).isTrue()
        }
    }

    @Test
    fun `password, code, number and address fields have no emoji key and cannot open the pad`() {
        for (field in Fields.SECRET + Fields.NUMERIC + Fields.ADDRESS + Fields.RAW_KEYS) {
            val rig = Rig().start(field)
            assertWithMessage("$field").that(rig.state.layout.emojiKey).isFalse()

            rig.openPad()
            assertWithMessage("$field").that(rig.state.emojiPad).isFalse()

            rig.emoji("😀")
            assertWithMessage("$field").that(rig.text).isEmpty()
            assertWithMessage("$field").that(rig.usedEmoji).isEmpty()
        }
    }

    // ---- Opening and closing ---------------------------------------------------------------

    @Test
    fun `the pad opens and the key back to the letters closes it`() {
        val rig = Rig().start()
        assertThat(rig.state.emojiPad).isFalse()

        rig.openPad()
        assertThat(rig.state.emojiPad).isTrue()

        rig.closePad()
        assertThat(rig.state.emojiPad).isFalse()
        assertThat(rig.state.layout.layer).isEqualTo(Layer.LETTERS)
    }

    @Test
    fun `opening the pad from the symbols leads back to the letters`() {
        val rig = Rig().start()
        rig.controller.onKey(KeyAction.ShowLayer(Layer.SYMBOLS))

        rig.openPad().closePad()

        assertThat(rig.state.layout.layer).isEqualTo(Layer.LETTERS)
    }

    @Test
    fun `a new field starts on the keys again`() {
        val rig = Rig().start().openPad()

        rig.start(Fields.SEARCH)

        assertThat(rig.state.emojiPad).isFalse()
    }

    @Test
    fun `the pad stays open while emoji, spaces and deletes are typed`() {
        val rig = Rig().start().openPad()

        rig.emoji("😀").space().emoji("🙏").backspace()

        assertThat(rig.state.emojiPad).isTrue()
        assertThat(rig.text).isEqualTo("😀 ")
    }

    @Test
    fun `the pad closes when the field turns out to be private`() {
        val rig = Rig().start().openPad()

        rig.controller.onSettingsChanged(
            KeyboardSettings(),
            com.shuddhatype.core.ime.privacy.FieldPolicyEvaluator.evaluate(Fields.PASSWORD, KeyboardSettings()),
        )

        assertThat(rig.state.emojiPad).isFalse()
    }

    // ---- Typing ----------------------------------------------------------------------------

    @Test
    fun `an emoji goes into the field as it is`() {
        val rig = Rig().start().openPad()

        rig.emoji("🙏").emoji("🇳🇵").emoji("❤️")

        assertThat(rig.text).isEqualTo("🙏🇳🇵❤️")
        assertThat(rig.editor.composingText).isEmpty()
    }

    @Test
    fun `an emoji ends the Roman word being typed, and the word is learned`() {
        val rig = Rig().start(language = InputLanguage.NEPALI_ROMAN).type("ramro").openPad()

        rig.emoji("😀")

        assertThat(rig.text).isEqualTo("राम्रो😀")
        assertThat(rig.editor.composingText).isEmpty()
        assertThat(rig.learnedWords).containsExactly("राम्रो")
        assertThat(rig.state.strip.items).isEmpty()
    }

    @Test
    fun `an emoji after a space leaves the space alone`() {
        val rig = Rig().start(language = InputLanguage.NEPALI_ROMAN).type("ramro ").openPad()

        rig.emoji("😀")

        assertThat(rig.text).isEqualTo("राम्रो 😀")
        assertThat(rig.learnedWords).containsExactly("राम्रो")
    }

    @Test
    fun `a shortcut typed right before an emoji still expands`() {
        val rig = Rig()
        rig.addShortcut(7, "pp", "प्रेरक मल्टिपर्पोज")
        rig.start(language = InputLanguage.ENGLISH).type("pp").openPad()

        rig.emoji("🙏")

        assertThat(rig.text).isEqualTo("प्रेरक मल्टिपर्पोज🙏")
        assertThat(rig.usedShortcuts).containsExactly(7L)
    }

    @Test
    fun `a word typed right after an emoji is a word of its own and is learned`() {
        val rig = Rig().start(language = InputLanguage.NEPALI_ROMAN).openPad().emoji("🙏").closePad()

        rig.type("dhanyabad ")
        rig.type("ghar ")

        assertThat(rig.text).isEqualTo("🙏धन्यवाद घर ")
        assertThat(rig.learnedWords).contains("धन्यवाद")
    }

    @Test
    fun `one delete takes a whole emoji, whatever it is made of`() {
        for (emoji in listOf("😀", "❤️", "🇳🇵", "🕉️", "👍🏽", "👨‍👩‍👧")) {
            val rig = Rig().start().type("ghar ").openPad().emoji(emoji)

            rig.backspace()

            assertWithMessage(emoji).that(rig.text).isEqualTo("घर ")
        }
    }

    @Test
    fun `no capital letter is forced after an emoji in Nepali`() {
        val rig = Rig().start(language = InputLanguage.NEPALI_ROMAN).openPad().emoji("😀").closePad()

        assertThat(rig.state.layout.shifted).isFalse()
    }

    // ---- Remembering -----------------------------------------------------------------------

    @Test
    fun `a picked emoji is reported as used`() {
        val rig = Rig().start().openPad()

        rig.emoji("😀").emoji("🙏").emoji("😀")

        assertThat(rig.usedEmoji).containsExactly("😀", "🙏", "😀").inOrder()
    }

    @Test
    fun `nothing is remembered in incognito mode`() {
        val rig = Rig().start(settings = KeyboardSettings(incognito = true)).openPad()

        rig.emoji("😀")

        assertThat(rig.text).isEqualTo("😀")
        assertThat(rig.usedEmoji).isEmpty()
    }

    @Test
    fun `nothing is remembered in a private browser tab`() {
        val rig = Rig().start(Fields.PRIVATE_TAB).openPad()

        rig.emoji("🙏")

        assertThat(rig.text).isEqualTo("🙏")
        assertThat(rig.usedEmoji).isEmpty()
    }

    @Test
    fun `an emoji is never learned as a word`() {
        val rig = Rig().start().openPad()

        rig.emoji("😀").space().emoji("🙏").space()

        assertThat(rig.learned).isEmpty()
    }
}
