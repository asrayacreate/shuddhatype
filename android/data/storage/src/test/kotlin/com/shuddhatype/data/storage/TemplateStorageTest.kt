package com.shuddhatype.data.storage

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.nepali.TemplateProblem
import com.shuddhatype.data.storage.ShuddhaStorage.Companion.TEMPLATES_FILE
import kotlinx.coroutines.flow.first
import org.junit.Test

class TemplateStorageTest : StorageTestBase() {

    private val body = "श्रीमान् [नाम] ज्यू,\n\nकाम सम्पन्न भएको जानकारी गराउँदछु।\n\nभवदीय,\n[पूरा नाम]"

    private suspend fun ShuddhaStorage.letters(): List<SavedTemplate> = templates.templates.first()

    private fun saved(result: SaveTemplateResult): Long = (result as SaveTemplateResult.Saved).id

    private fun rejected(result: SaveTemplateResult): TemplateRejection = (result as SaveTemplateResult.Rejected).reason

    @Test
    fun `a new storage has no letters`() = storageTest {
        assertThat(open().letters()).isEmpty()
        assertThat(raw(TEMPLATES_FILE)).doesNotContain("श्रीमान्")
    }

    @Test
    fun `a saved letter can be read back with its line breaks`() = storageTest {
        val storage = open()

        val id = saved(storage.templates.save(0, "काम सम्पन्न पत्र", body))

        assertThat(storage.letters()).containsExactly(SavedTemplate(id, "काम सम्पन्न पत्र", body))
        assertThat(storage.letters().single().body.lines()).hasSize(6)
    }

    @Test
    fun `name and text are trimmed and Windows line ends are made plain`() = storageTest {
        val storage = open()

        storage.templates.save(0, "  ताकेता पत्र \n", "\n\nपहिलो हरफ\r\nदोस्रो हरफ\r\n  ")

        val letter = storage.letters().single()
        assertThat(letter.name).isEqualTo("ताकेता पत्र")
        assertThat(letter.body).isEqualTo("पहिलो हरफ\nदोस्रो हरफ")
    }

    @Test
    fun `letters are listed in the order they were added`() = storageTest {
        val storage = open()
        storage.templates.save(0, "पहिलो पत्र", "एक")
        storage.templates.save(0, "दोस्रो पत्र", "दुई")
        storage.templates.save(0, "तेस्रो पत्र", "तीन")

        assertThat(storage.letters().map { it.name }).containsExactly("पहिलो पत्र", "दोस्रो पत्र", "तेस्रो पत्र").inOrder()
    }

    @Test
    fun `editing keeps the id and the place in the list`() = storageTest {
        val storage = open()
        val first = saved(storage.templates.save(0, "पहिलो पत्र", "एक"))
        storage.templates.save(0, "दोस्रो पत्र", "दुई")

        val again = saved(storage.templates.save(first, "पहिलो पत्र (नयाँ)", "एक, सच्याइएको"))

        assertThat(again).isEqualTo(first)
        assertThat(storage.letters().map { it.name }).containsExactly("पहिलो पत्र (नयाँ)", "दोस्रो पत्र").inOrder()
        assertThat(storage.letters().first().body).isEqualTo("एक, सच्याइएको")
    }

    @Test
    fun `saving under a name that is taken replaces that letter`() = storageTest {
        val storage = open()
        val first = saved(storage.templates.save(0, "ताकेता पत्र", "पुरानो बेहोरा"))

        val second = saved(storage.templates.save(0, "ताकेता पत्र", "नयाँ बेहोरा"))

        assertThat(second).isEqualTo(first)
        assertThat(storage.letters()).containsExactly(SavedTemplate(first, "ताकेता पत्र", "नयाँ बेहोरा"))
    }

    @Test
    fun `renaming a letter to the name of another leaves one letter with that name`() = storageTest {
        val storage = open()
        val first = saved(storage.templates.save(0, "पहिलो पत्र", "एक"))
        saved(storage.templates.save(0, "दोस्रो पत्र", "दुई"))

        storage.templates.save(first, "दोस्रो पत्र", "एक")

        assertThat(storage.letters()).containsExactly(SavedTemplate(first, "दोस्रो पत्र", "एक"))
    }

    @Test
    fun `deleting removes only that letter and an unknown id is ignored`() = storageTest {
        val storage = open()
        val first = saved(storage.templates.save(0, "पहिलो पत्र", "एक"))
        val second = saved(storage.templates.save(0, "दोस्रो पत्र", "दुई"))

        storage.templates.delete(first)
        storage.templates.delete(999)

        assertThat(storage.letters()).containsExactly(SavedTemplate(second, "दोस्रो पत्र", "दुई"))
    }

    @Test
    fun `broken letters are refused with the reason`() = storageTest {
        val storage = open()

        assertThat(rejected(storage.templates.save(0, "क", "पाठ"))).isEqualTo(TemplateRejection.Invalid(TemplateProblem.NAME_TOO_SHORT))
        assertThat(rejected(storage.templates.save(0, "दुई\nहरफ", "पाठ")))
            .isEqualTo(TemplateRejection.Invalid(TemplateProblem.NAME_HAS_LINE_BREAK))
        assertThat(rejected(storage.templates.save(0, "नाम", "   "))).isEqualTo(TemplateRejection.Invalid(TemplateProblem.BODY_EMPTY))
        assertThat(rejected(storage.templates.save(0, "नाम", "क".repeat(4001))))
            .isEqualTo(TemplateRejection.Invalid(TemplateProblem.BODY_TOO_LONG))
        assertThat(storage.letters()).isEmpty()
    }

    @Test
    fun `a letter may hold names, addresses, phone numbers and amounts`() = storageTest {
        val storage = open()
        val practical = "प्रेरक बहुउद्देश्यीय प्रा. लि.\nहेटौंडा-२, मकवानपुर\nफोन: 9841234567 | इमेल: info@example.com\n" +
            "कुल रकम: रु. ५,४५,००० (अक्षरमा: पाँच लाख पैँतालिस हजार)\nमिति: २०८३/०९/०६"

        assertThat(storage.templates.save(0, "कोटेशन (आफ्नो)", practical)).isInstanceOf(SaveTemplateResult.Saved::class.java)
        assertThat(storage.letters().single().body).isEqualTo(practical)
    }

    @Test
    fun `a letter about a password is an ordinary letter`() = storageTest {
        val storage = open()

        val result = storage.templates.save(0, "पासवर्ड रिसेट निवेदन", "विषय: पासवर्ड रिसेट गरिदिनुहुन।\n\nमेरो खाताको पासवर्ड बिर्सिएँ।")

        assertThat(result).isInstanceOf(SaveTemplateResult.Saved::class.java)
    }

    @Test
    fun `a letter cannot be a place to keep a password, OTP or PIN`() = storageTest {
        val storage = open()

        for (name in listOf("password", "Password", "pw", "otp", "PIN", "पासवर्ड", "पिन")) {
            assertThat(rejected(storage.templates.save(0, name, "केही पाठ"))).isEqualTo(TemplateRejection.SensitiveContent)
        }
        for (text in listOf("password: hunter2", "मेरो पासवर्ड = गोप्य१२३", "ATM PIN: 4821", "otp=482913")) {
            assertThat(rejected(storage.templates.save(0, "मेरो टिपोट", text))).isEqualTo(TemplateRejection.SensitiveContent)
        }
        assertThat(storage.letters()).isEmpty()
        assertThat(raw(TEMPLATES_FILE)).doesNotContain("hunter2")
        assertThat(raw(TEMPLATES_FILE)).doesNotContain("4821")
    }

    @Test
    fun `letters are still there after a restart and ids are never reused`() = storageTest {
        val first = open()
        val a = saved(first.templates.save(0, "पहिलो पत्र", "एक"))
        val b = saved(first.templates.save(0, "दोस्रो पत्र", "दुई"))
        first.templates.delete(b)

        val second = open()
        assertThat(second.letters()).containsExactly(SavedTemplate(a, "पहिलो पत्र", "एक"))
        val c = saved(second.templates.save(0, "तेस्रो पत्र", "तीन"))
        assertThat(c).isGreaterThan(b)
    }

    @Test
    fun `no more than the maximum number of letters is stored`() = storageTest {
        val storage = open()
        repeat(TemplatePolicy.MAX_TEMPLATES) { index ->
            assertThat(storage.templates.save(0, "पत्र $index", "बेहोरा")).isInstanceOf(SaveTemplateResult.Saved::class.java)
        }

        assertThat(rejected(storage.templates.save(0, "एक बढी", "बेहोरा"))).isEqualTo(TemplateRejection.LimitReached)
        // Changing one that exists is still possible.
        val existing = storage.letters().first()
        assertThat(storage.templates.save(existing.id, existing.name, "नयाँ बेहोरा")).isInstanceOf(SaveTemplateResult.Saved::class.java)
        assertThat(storage.letters()).hasSize(TemplatePolicy.MAX_TEMPLATES)
    }

    @Test
    fun `a file changed by hand is cleaned of entries that may not be stored`() = storageTest {
        writeRaw(
            TEMPLATES_FILE,
            """{"version":1,"nextId":3,"items":[
                {"id":1,"name":"ठीक पत्र","body":"बेहोरा"},
                {"id":2,"name":"password","body":"hunter2"},
                {"id":7,"name":"ठीक पत्र","body":"उही नामको अर्को"},
                {"id":1,"name":"दोहोरो आईडी","body":"बेहोरा"},
                {"id":0,"name":"शून्य आईडी","body":"बेहोरा"},
                {"id":8,"name":"क","body":"छोटो नाम"}
            ]}""",
        )

        val storage = open()

        assertThat(storage.letters()).containsExactly(SavedTemplate(1, "ठीक पत्र", "बेहोरा"))
        // The highest id ever seen stays reserved.
        assertThat(saved(storage.templates.save(0, "नयाँ पत्र", "बेहोरा"))).isEqualTo(9)
        assertThat(raw(TEMPLATES_FILE)).doesNotContain("hunter2")
    }

    @Test
    fun `a damaged file gives an empty list and can be used again`() = storageTest {
        writeRaw(TEMPLATES_FILE, "{ this is not json")

        val storage = open()

        assertThat(storage.letters()).isEmpty()
        assertThat(storage.templates.save(0, "नयाँ पत्र", "बेहोरा")).isInstanceOf(SaveTemplateResult.Saved::class.java)
        assertThat(storage.letters()).hasSize(1)
    }

    @Test
    fun `clearing erases every letter from the file`() = storageTest {
        val storage = open()
        storage.templates.save(0, "पहिलो पत्र", "गोप्यबेहोरा")

        storage.templates.clearAll()

        assertThat(storage.letters()).isEmpty()
        assertThat(raw(TEMPLATES_FILE)).doesNotContain("गोप्यबेहोरा")
    }
}
