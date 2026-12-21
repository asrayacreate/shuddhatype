package com.shuddhatype.core.ime

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.TextClassifier
import com.shuddhatype.core.ime.emoji.EmojiCatalog
import com.shuddhatype.core.ime.emoji.EmojiTab
import com.shuddhatype.core.ime.layout.KeyAction
import com.shuddhatype.core.ime.sticker.StickerFiles
import com.shuddhatype.core.ime.sticker.StickerMaker
import com.shuddhatype.core.ime.sticker.StickerText
import java.io.File
import org.junit.Test

/**
 * Word stickers: which words get which look, what the tab lists, how the picture file is named
 * and cleaned up, and that nothing but the one picture is ever handed out. The drawing itself
 * needs a real phone to be seen.
 */
class StickerTest {

    // ---- Words to a look -------------------------------------------------------------------

    @Test
    fun `sixteen ready greetings, each with its own picture on the chip`() {
        assertThat(StickerMaker.PHRASES).hasSize(16)
        assertThat(StickerMaker.PHRASES.map { it.text }).containsNoDuplicates()
        for (phrase in StickerMaker.PHRASES) {
            assertWithMessage(phrase.text).that(TextClassifier.isEmoji(phrase.emoji)).isTrue()
        }
        assertThat(StickerMaker.PHRASES.map { it.text })
            .containsAtLeast("दशैंको शुभकामना", "तिहारको शुभकामना", "जन्मदिनको शुभकामना", "नयाँ वर्षको शुभकामना", "शुभ विवाह", "धन्यवाद")
        // The birthday leads: it is what the tab shows when nothing has been typed.
        assertThat(StickerMaker.PHRASES.first().text).isEqualTo("जन्मदिनको शुभकामना")
    }

    @Test
    fun `the more exact word decides the look`() {
        // जन्मदिनको शुभकामना is a birthday before it is a greeting.
        assertThat(StickerMaker.emojiFor("जन्मदिनको शुभकामना")).isEqualTo("🎂")
        assertThat(StickerMaker.emojiFor("दशैंको शुभकामना")).isEqualTo("🌺")
        assertThat(StickerMaker.emojiFor("तिहारको शुभकामना")).isEqualTo("🪔")
        assertThat(StickerMaker.emojiFor("शुभकामना")).isEqualTo("🎉")
        assertThat(StickerMaker.emojiFor("शुभ विवाह")).isEqualTo("💍")
    }

    @Test
    fun `roman spellings and the short and long vowel signs find the same look`() {
        assertThat(StickerMaker.emojiFor("Dashain ko shubhakamana")).isEqualTo("🌺")
        assertThat(StickerMaker.emojiFor("happy BIRTHDAY dai")).isEqualTo("🎂")
        assertThat(StickerMaker.emojiFor("शुभ रात्री")).isEqualTo("🌙")
        assertThat(StickerMaker.emojiFor("शुभ रात्रि")).isEqualTo("🌙")
        assertThat(StickerMaker.emojiFor("दशैँको शुभकामना")).isEqualTo("🌺")
        assertThat(StickerMaker.styleOrder("शुभ रात्रि")).isEqualTo(StickerMaker.styleOrder("शुभ रात्री"))
    }

    @Test
    fun `words the table does not know still get a sticker, and a long message gets no symbol`() {
        assertThat(StickerMaker.emojiFor("आज भेटौं है")).isEqualTo("✨")
        assertThat(StickerMaker.emojiFor("   ")).isEmpty()
        assertThat(StickerMaker.emojiFor("भोलि बिहान दस बजे कार्यालयमा बैठक छ, सबै जना समयमै आउनुहोला")).isEmpty()
    }

    @Test
    fun `every design is offered once, the one that suits the words first`() {
        assertThat(StickerMaker.styleCount).isEqualTo(8)
        for (words in listOf("दशैंको शुभकामना", "शुभ रात्री", "धन्यवाद", "आज भेटौं है", "Congratulations")) {
            val order = StickerMaker.styleOrder(words)
            assertWithMessage(words).that(order).containsExactlyElementsIn(0 until StickerMaker.styleCount)
            assertWithMessage(words).that(order).containsNoDuplicates()
        }
        assertThat(StickerMaker.styleOrder("दशैंको शुभकामना").first()).isEqualTo(7)
        assertThat(StickerMaker.styleOrder("शुभ रात्री").first()).isEqualTo(6)
        assertThat(StickerMaker.styleOrder("आज भेटौं है").first()).isEqualTo(0)
    }

    // ---- The tab ---------------------------------------------------------------------------

    @Test
    fun `the sticker tab stands first, but the pad never opens on it`() {
        assertThat(EmojiCatalog.TABS.first()).isEqualTo(EmojiTab.Stickers)
        assertThat(EmojiCatalog.iconOf(EmojiTab.Stickers)).isEqualTo("✍️")
        assertThat(EmojiCatalog.emojiOf(EmojiTab.Stickers, listOf("🙏"))).isEmpty()
        assertThat(EmojiCatalog.openingTab(emptyList())).isNotEqualTo(EmojiTab.Stickers)
        assertThat(EmojiCatalog.openingTab(listOf("🙏"))).isNotEqualTo(EmojiTab.Stickers)
    }

    @Test
    fun `a chip shows the words shortened, with the picture that suits them`() {
        assertThat(StickerText.short("धन्यवाद")).isEqualTo("धन्यवाद")
        val long = "भोलि बिहान दस बजे कार्यालयमा बैठक छ"
        assertThat(StickerText.short(long).length).isAtMost(StickerText.CHIP_CHARS)
        assertThat(StickerText.short(long)).endsWith("…")
        assertThat(StickerText.short(long, StickerText.PROMPT_CHARS).length).isAtMost(StickerText.PROMPT_CHARS)

        assertThat(StickerText.ownChip("दशैंको शुभकामना")).isEqualTo("🌺 दशैंको शुभकामना")
        assertThat(StickerText.ownChip("आज भेटौं है")).isEqualTo("✨ आज भेटौं है")
        // Too long for a symbol: the chip is marked as the user's own words instead.
        assertThat(StickerText.ownChip("भोलि बिहान दस बजे कार्यालयमा बैठक छ, सबै जना समयमै आउनुहोला")).startsWith(StickerText.OWN_WORDS_MARK + " ")
        assertThat(StickerText.phraseChip(StickerMaker.PHRASES.first())).isEqualTo("🎂 जन्मदिनको शुभकामना")
    }

    @Test
    fun `a sticker is made of the line the cursor stands on, and of no other line`() {
        assertThat(StickerText.lineAtCursor("नमस्ते ", "साथी")).isEqualTo("नमस्ते साथी")
        assertThat(StickerText.lineAtCursor("पहिलो हरफ\nदोस्रो ", "हरफ\nतेस्रो हरफ")).isEqualTo("दोस्रो हरफ")
        assertThat(StickerText.lineAtCursor("  धन्यवाद  ", "")).isEqualTo("धन्यवाद")
        assertThat(StickerText.lineAtCursor("हरफ\n", "")).isEmpty()
        assertThat(StickerText.lineAtCursor(null, null)).isEmpty()
        assertThat(StickerText.lineAtCursor("क".repeat(300), "ख".repeat(300)).length).isAtMost(StickerText.MAX_CHARS)
    }

    // ---- Sending ---------------------------------------------------------------------------

    @Test
    fun `a sticker is offered only where the text box takes pictures`() {
        assertThat(StickerFiles.takesPng(arrayOf("image/png"))).isTrue()
        assertThat(StickerFiles.takesPng(arrayOf("image/gif", "image/*"))).isTrue()
        assertThat(StickerFiles.takesPng(arrayOf("*/*"))).isTrue()
        assertThat(StickerFiles.takesPng(arrayOf("IMAGE/PNG"))).isTrue()
        assertThat(StickerFiles.takesPng(arrayOf("image/gif", "image/jpeg", "video/*"))).isFalse()
        assertThat(StickerFiles.takesPng(emptyArray())).isFalse()
        assertThat(StickerFiles.takesPng(null)).isFalse()
    }

    @Test
    fun `the word being typed is put down as shown before a sticker goes in`() {
        val rig = Rig().start(language = InputLanguage.NEPALI_ROMAN).type("dhanyabad")
        val shown = rig.editor.composingText
        assertThat(shown).isNotEmpty()

        assertThat(rig.controller.onPictureSending()).isTrue()

        assertThat(rig.editor.composingText).isEmpty()
        assertThat(rig.text).isEqualTo(shown)
        // Nothing was typed by the sticker itself, and a word cut short by it is not learned.
        assertThat(rig.learnedWords).isEmpty()
    }

    @Test
    fun `no sticker goes into a password or a code`() {
        for (field in listOf(Fields.PASSWORD, Fields.VISIBLE_PASSWORD, Fields.WEB_PASSWORD, Fields.NUMBER_PIN)) {
            val rig = Rig().start(field)
            rig.controller.onKey(KeyAction.Input("a"))
            val before = rig.text
            assertThat(rig.controller.onPictureSending()).isFalse()
            assertThat(rig.text).isEqualTo(before)
            assertThat(rig.state.emojiPad).isFalse()
        }
    }

    // ---- The picture file ------------------------------------------------------------------

    @Test
    fun `every sticker gets a name of its own`() {
        assertThat(StickerFiles.nameFor(1_000L)).isEqualTo("sticker-1000.png")
        assertThat(StickerFiles.nameFor(1_000L)).isNotEqualTo(StickerFiles.nameFor(1_001L))
        assertThat(StickerFiles.authority("com.shuddhatype.app")).isEqualTo("com.shuddhatype.app.stickers")
    }

    @Test
    fun `only the newest few stickers are kept, and none for long`() {
        val now = 10_000_000L
        val names = listOf(1, 2, 3, 4, 5).map { StickerFiles.nameFor(now - it * 1_000L) }
        // The two newest stay for a chat app that is still reading them; the rest go.
        assertThat(StickerFiles.stale(names, now)).containsExactlyElementsIn(names.drop(2))
        assertThat(StickerFiles.stale(names, now, keep = 0)).containsExactlyElementsIn(names)
        assertThat(StickerFiles.stale(emptyList(), now)).isEmpty()

        // A sticker older than an hour goes even when it is the only one.
        val old = StickerFiles.nameFor(now - StickerFiles.MAX_AGE_MILLIS - 1)
        val fresh = StickerFiles.nameFor(now - 5_000L)
        assertThat(StickerFiles.stale(listOf(old), now)).containsExactly(old)
        assertThat(StickerFiles.stale(listOf(old, fresh), now)).containsExactly(old)
    }

    @Test
    fun `anything in the sticker folder that is not a sticker is removed`() {
        val now = 10_000_000L
        val fresh = StickerFiles.nameFor(now - 1L)
        val strangers = listOf("sticker.png", "notes.txt", "sticker-abc.png", "sticker-12.jpg")
        assertThat(StickerFiles.stale(strangers + fresh, now)).containsExactlyElementsIn(strangers)
    }

    // ---- What the manifest promises --------------------------------------------------------

    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val provider = Regex("""<provider[\s\S]*?</provider>""").findAll(manifest).toList()

    @Test
    fun `no app can ask for a sticker by itself`() {
        assertThat(provider).hasSize(1)
        val declared = provider.single().value
        assertThat(declared).contains("""android:name=".sticker.StickerProvider"""")
        assertThat(declared).contains("""android:exported="false"""")
        assertThat(declared).contains("""android:grantUriPermissions="true"""")
        // Named after the app, so two builds on one phone do not fight over it.
        assertThat(declared).contains("android:authorities=\"\${applicationId}.stickers\"")
        assertThat(declared).doesNotContain("android:permission=")
        assertThat(declared).doesNotContain("readPermission")
    }

    @Test
    fun `only the sticker folder of the cache can be handed out`() {
        val paths = File("src/main/res/xml/sticker_paths.xml").readText()
        val entries = Regex("""<([a-z-]+-path)\b[^>]*path="([^"]*)"""").findAll(paths).map { it.groupValues[1] to it.groupValues[2] }.toList()
        assertThat(entries).containsExactly("cache-path" to "${StickerFiles.DIRECTORY}/")
        for (wide in listOf("root-path", "external-path", "files-path", "external-files-path", "external-cache-path", "external-media-path")) {
            assertWithMessage(wide).that(paths).doesNotContain("<$wide")
        }
    }
}
