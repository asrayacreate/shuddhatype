package com.shuddhatype.data.storage

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.data.storage.ShuddhaStorage.Companion.EMOJI_FILE
import kotlinx.coroutines.flow.first
import org.junit.Test

class EmojiStorageTest : StorageTestBase() {

    private suspend fun ShuddhaStorage.recent(): List<String> = recentEmoji.recent.first()

    @Test
    fun `a new storage has no recent emoji and writes no file for them`() = storageTest {
        assertThat(open().recent()).isEmpty()
        assertThat(file(EMOJI_FILE).exists()).isFalse()
    }

    @Test
    fun `the newest emoji comes first and each one is listed once`() = storageTest {
        val storage = open()

        for (emoji in listOf("😀", "🙏", "❤️", "🙏")) storage.recentEmoji.recordUse(emoji)

        assertThat(storage.recent()).containsExactly("🙏", "❤️", "😀").inOrder()
    }

    @Test
    fun `recent emoji survive a restart`() = storageTest {
        open().recentEmoji.recordUse("🇳🇵")

        assertThat(open().recent()).containsExactly("🇳🇵")
    }

    @Test
    fun `only the last sixteen are kept`() = storageTest {
        val storage = open()
        // Twenty different pictures, 😀 first and so the oldest.
        val twenty = (0 until 20).map { String(Character.toChars(0x1F600 + it)) }

        for (emoji in twenty) storage.recentEmoji.recordUse(emoji)

        assertThat(storage.recent()).hasSize(EmojiPolicy.MAX_RECENT)
        assertThat(storage.recent().first()).isEqualTo(twenty.last())
        assertThat(storage.recent()).doesNotContain(twenty.first())
    }

    @Test
    fun `anything that is not a picture is refused`() = storageTest {
        val storage = open()

        for (text in listOf("", "a", "नमस्ते", "1234", "hunter2", "😀!", "नमस्ते🙏", " ", "😀".repeat(13))) {
            storage.recentEmoji.recordUse(text)
        }

        assertThat(storage.recent()).isEmpty()
        assertThat(raw(EMOJI_FILE)).doesNotContain("hunter2")
        assertThat(raw(EMOJI_FILE)).doesNotContain("नमस्ते")
    }

    @Test
    fun `text put into the file by hand is dropped when it is read`() = storageTest {
        writeRaw(EMOJI_FILE, """{"version":1,"recent":["😀","मेरो पासवर्ड","🙏","😀","abc123"]}""")

        val storage = open()

        assertThat(storage.recent()).containsExactly("😀", "🙏").inOrder()
        // The next write cleans the file itself.
        storage.recentEmoji.recordUse("❤️")
        assertThat(raw(EMOJI_FILE)).doesNotContain("पासवर्ड")
        assertThat(raw(EMOJI_FILE)).doesNotContain("abc123")
    }

    @Test
    fun `an unreadable file is replaced instead of crashing the keyboard`() = storageTest {
        writeRaw(EMOJI_FILE, "{ not json")

        val storage = open()

        assertThat(storage.recent()).isEmpty()
        storage.recentEmoji.recordUse("😀")
        assertThat(storage.recent()).containsExactly("😀")
    }

    @Test
    fun `clearing removes them all`() = storageTest {
        val storage = open()
        storage.recentEmoji.recordUse("😀")
        storage.recentEmoji.recordUse("🙏")

        storage.recentEmoji.clear()

        assertThat(storage.recent()).isEmpty()
        assertThat(raw(EMOJI_FILE)).doesNotContain("😀")
        assertThat(open().recent()).isEmpty()
    }
}
