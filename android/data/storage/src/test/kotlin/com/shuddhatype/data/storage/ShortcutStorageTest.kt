package com.shuddhatype.data.storage

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.suggest.Shortcut
import com.shuddhatype.core.suggest.ShortcutError
import com.shuddhatype.data.storage.SaveShortcutResult.Rejected
import com.shuddhatype.data.storage.SaveShortcutResult.Saved
import com.shuddhatype.data.storage.ShuddhaStorage.Companion.SHORTCUTS_FILE
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertThrows
import org.junit.Test

class ShortcutStorageTest : StorageTestBase() {

    private val address = "वडा नं. 4, काठमाडौं"

    private suspend fun FileShortcutRepository.all() = shortcuts.first()

    /**
     * "sca", "scb", ... "scz", "scba", ...: triggers made of letters only. The prefix keeps a
     * generated name from being a secret word by chance (number 412 alone would spell "pw").
     */
    private fun letters(number: Int): String = "sc" + number.toString(26).map { 'a' + it.digitToInt(26) }.joinToString("")

    @Test
    fun `a new storage has no shortcuts`() = storageTest {
        assertThat(open().shortcuts.all()).isEmpty()
    }

    @Test
    fun `a saved shortcut can be read back`() = storageTest {
        val repository = open().shortcuts
        assertThat(repository.save(Shortcut(trigger = "addr", expansion = address))).isEqualTo(Saved(1))
        assertThat(repository.all()).containsExactly(Shortcut(id = 1, trigger = "addr", expansion = address, usageCount = 0))
    }

    @Test
    fun `the trigger is trimmed and lower-cased and the text is trimmed`() = storageTest {
        val repository = open().shortcuts
        repository.save(Shortcut(trigger = "  Addr ", expansion = "  नमस्ते साथी  "))
        assertThat(repository.all()).containsExactly(Shortcut(1, "addr", "नमस्ते साथी", 0))
    }

    @Test
    fun `editing keeps the id and the usage count`() = storageTest {
        val repository = open().shortcuts
        val id = repository.upsert(Shortcut(trigger = "addr", expansion = address))
        repository.recordUse(id)
        repository.recordUse(id)

        assertThat(repository.save(Shortcut(id = id, trigger = "ghar", expansion = "नयाँ ठेगाना"))).isEqualTo(Saved(id))
        assertThat(repository.all()).containsExactly(Shortcut(id, "ghar", "नयाँ ठेगाना", 2))
    }

    @Test
    fun `deleting removes only that shortcut`() = storageTest {
        val repository = open().shortcuts
        val first = repository.upsert(Shortcut(trigger = "addr", expansion = address))
        val second = repository.upsert(Shortcut(trigger = "nam", expansion = "नमस्ते"))
        repository.delete(first)
        repository.delete(999)

        assertThat(repository.all()).containsExactly(Shortcut(second, "nam", "नमस्ते", 0))
        assertThat(raw(SHORTCUTS_FILE)).doesNotContain("काठमाडौं")
    }

    @Test
    fun `using a shortcut counts up and an unknown id is ignored`() = storageTest {
        val repository = open().shortcuts
        val id = repository.upsert(Shortcut(trigger = "nam", expansion = "नमस्ते"))
        repeat(3) { repository.recordUse(id) }
        repository.recordUse(999)
        assertThat(repository.all().single().usageCount).isEqualTo(3)
    }

    @Test
    fun `saving the same shortcut twice does not make a copy`() = storageTest {
        val repository = open().shortcuts
        val first = repository.save(Shortcut(trigger = "nam", expansion = "नमस्ते"))
        val second = repository.save(Shortcut(trigger = " NAM", expansion = "नमस्ते "))
        assertThat(second).isEqualTo(first)
        assertThat(repository.all()).hasSize(1)
    }

    @Test
    fun `one trigger may have several texts`() = storageTest {
        val repository = open().shortcuts
        repository.save(Shortcut(trigger = "nam", expansion = "नमस्ते"))
        repository.save(Shortcut(trigger = "nam", expansion = "नमस्कार"))
        assertThat(repository.all().map { it.expansion }).containsExactly("नमस्ते", "नमस्कार")
    }

    @Test
    fun `broken shortcuts are refused with the reason`() = storageTest {
        val repository = open().shortcuts
        val cases = mapOf(
            Shortcut(trigger = "  ", expansion = "नमस्ते") to ShortcutError.EMPTY_TRIGGER,
            Shortcut(trigger = "two words", expansion = "नमस्ते") to ShortcutError.TRIGGER_HAS_SPACE,
            Shortcut(trigger = "n", expansion = "नमस्ते") to ShortcutError.TRIGGER_TOO_SHORT,
            Shortcut(trigger = "x".repeat(25), expansion = "नमस्ते") to ShortcutError.TRIGGER_TOO_LONG,
            Shortcut(trigger = "nam", expansion = "   ") to ShortcutError.EMPTY_EXPANSION,
            Shortcut(trigger = "nam", expansion = "क".repeat(2_001)) to ShortcutError.EXPANSION_TOO_LONG,
        )
        for ((shortcut, error) in cases) {
            assertThat(repository.save(shortcut)).isEqualTo(Rejected(ShortcutRejection.Invalid(error)))
        }
        assertThat(repository.all()).isEmpty()
    }

    @Test
    fun `practical details the user saves on purpose are accepted`() = storageTest {
        val repository = open().shortcuts
        val snippets = mapOf(
            "mail" to "ram@example.com",
            "phone" to "मेरो फोन 9801234567 हो",
            "mob" to "+977 98-01-23-45-67",
            "post" to "काठमाडौं 44600",
            "date" to "2081/05/12",
            "time" to "बिहान 10:30 बजे",
            "web" to "https://example.com/ramro",
            "fone" to "९८०१२३४५६७",
        )
        for ((trigger, text) in snippets) {
            assertThat(repository.save(Shortcut(trigger = trigger, expansion = text))).isInstanceOf(Saved::class.java)
        }
        assertThat(repository.all().map { it.expansion }).containsExactlyElementsIn(snippets.values)
        assertThat(open().shortcuts.all()).hasSize(snippets.size)
    }

    @Test
    fun `a text that is a labelled password, OTP or PIN is refused and never written`() = storageTest {
        val repository = open().shortcuts
        repository.save(Shortcut(trigger = "nam", expansion = "नमस्ते")) // so that the file exists
        val refused = listOf(
            "OTP 482913",
            "मेरो otp 4829 हो",
            "PIN 1234",
            "pin: abcd",
            "password: hunter",
            "Password = Ram@2024",
            "pw:secretword",
            "पासवर्ड: गोप्य",
            "ओटीपी 482913",
            "cvv 4821",
        )
        for (text in refused) {
            assertThat(repository.save(Shortcut(trigger = "me", expansion = text)))
                .isEqualTo(Rejected(ShortcutRejection.SensitiveContent))
        }
        assertThat(repository.all()).containsExactly(Shortcut(1, "nam", "नमस्ते", 0))
        val onDisk = raw(SHORTCUTS_FILE)
        for (secret in listOf("482913", "4829", "1234", "abcd", "hunter", "Ram@2024", "secretword", "गोप्य", "4821")) {
            assertThat(onDisk).doesNotContain(secret)
        }
    }

    @Test
    fun `a shortcut named after a secret is refused whatever its text is`() = storageTest {
        val repository = open().shortcuts
        for (trigger in listOf("password", "MyPassword", "pin", "otp", "cvv", "pwd", "पासवर्ड", "पिन")) {
            assertThat(repository.save(Shortcut(trigger = trigger, expansion = "केही पाठ")))
                .isEqualTo(Rejected(ShortcutRejection.SensitiveContent))
        }
        assertThat(repository.all()).isEmpty()
    }

    @Test
    fun `everyday snippets are accepted`() = storageTest {
        val repository = open().shortcuts
        val snippets = mapOf(
            "nam" to "नमस्ते, तपाईंलाई कस्तो छ?",
            "addr" to address,
            "ghar" to "घर नं. 12, वडा 5",
            "ty" to "Thank you for your message.",
            "kotha" to "कोठा 204",
            "pinterest" to "मेरो बोर्ड हेर्नुहोस्",
            "opinion" to "मेरो विचारमा",
        )
        for ((trigger, text) in snippets) {
            assertThat(repository.save(Shortcut(trigger = trigger, expansion = text))).isInstanceOf(Saved::class.java)
        }
        assertThat(repository.all()).hasSize(snippets.size)
    }

    @Test
    fun `upsert throws for a refused shortcut without quoting its text`() = storageTest {
        val repository = open().shortcuts
        val error = assertThrows(ShortcutRejectedException::class.java) {
            kotlinx.coroutines.runBlocking { repository.upsert(Shortcut(trigger = "bank", expansion = "pin: 4821")) }
        }
        assertThat(error.reason).isEqualTo(ShortcutRejection.SensitiveContent)
        assertThat(error.message).doesNotContain("4821")
        assertThat(error.message).doesNotContain("bank")
    }

    @Test
    fun `shortcuts are still there after a restart and ids are never reused`() = storageTest {
        var repository = open().shortcuts
        repository.upsert(Shortcut(trigger = "nam", expansion = "नमस्ते"))
        val deleted = repository.upsert(Shortcut(trigger = "addr", expansion = address))
        repository.delete(deleted)

        repository = open().shortcuts
        assertThat(repository.all()).containsExactly(Shortcut(1, "nam", "नमस्ते", 0))
        assertThat(repository.upsert(Shortcut(trigger = "ty", expansion = "धन्यवाद"))).isEqualTo(3)

        repository.clearAll()
        assertThat(repository.all()).isEmpty()
        assertThat(repository.upsert(Shortcut(trigger = "ty", expansion = "धन्यवाद"))).isEqualTo(4)
    }

    @Test
    fun `no more than the maximum number of shortcuts is stored`() = storageTest {
        val full = ShortcutsFile(
            nextId = ShortcutPolicy.MAX_SHORTCUTS + 1L,
            items = (1..ShortcutPolicy.MAX_SHORTCUTS).map { ShortcutEntry(it.toLong(), letters(it), "पाठ ${letters(it)}") },
        )
        writeRaw(SHORTCUTS_FILE, StorageJson.encodeToString(ShortcutsFile.serializer(), full))
        val repository = open().shortcuts
        assertThat(repository.all()).hasSize(ShortcutPolicy.MAX_SHORTCUTS)

        assertThat(repository.save(Shortcut(trigger = "extra", expansion = "एउटा थप")))
            .isEqualTo(Rejected(ShortcutRejection.LimitReached))
        // Editing an existing one is still possible when the list is full.
        assertThat(repository.save(Shortcut(id = 1, trigger = "first", expansion = "पहिलो"))).isEqualTo(Saved(1))
        assertThat(repository.all()).hasSize(ShortcutPolicy.MAX_SHORTCUTS)
    }

    @Test
    fun `an older file is cleaned of entries that may not be stored`() = storageTest {
        writeRaw(
            SHORTCUTS_FILE,
            """
            {"version":1,"nextId":2,"items":[
              {"id":1,"trigger":"NAM","expansion":"नमस्ते","uses":-4},
              {"id":2,"trigger":"otp","expansion":"482913"},
              {"id":3,"trigger":"password","expansion":"hunter"},
              {"id":1,"trigger":"dup","expansion":"दोहोरिएको"},
              {"id":0,"trigger":"zero","expansion":"शून्य"},
              {"id":9,"trigger":"bank","expansion":"PIN 7731"}
            ]}
            """.trimIndent(),
        )
        val repository = open().shortcuts
        repository.scrub()

        assertThat(repository.all()).containsExactly(Shortcut(1, "nam", "नमस्ते", 0))
        val onDisk = raw(SHORTCUTS_FILE)
        for (gone in listOf("482913", "hunter", "दोहोरिएको", "शून्य", "7731")) assertThat(onDisk).doesNotContain(gone)
        // Ids of removed entries are not handed out again.
        assertThat(repository.upsert(Shortcut(trigger = "ty", expansion = "धन्यवाद"))).isEqualTo(10)
    }

    @Test
    fun `a damaged file gives an empty list and can be used again`() = storageTest {
        writeRaw(SHORTCUTS_FILE, "[[[ not a shortcut file")
        val repository = open().shortcuts
        assertThat(repository.all()).isEmpty()
        repository.upsert(Shortcut(trigger = "nam", expansion = "नमस्ते"))
        assertThat(open().shortcuts.all()).containsExactly(Shortcut(1, "nam", "नमस्ते", 0))
    }
}
