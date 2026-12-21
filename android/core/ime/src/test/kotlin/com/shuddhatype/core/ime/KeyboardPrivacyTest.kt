package com.shuddhatype.core.ime

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.TranslationSettings
import com.shuddhatype.core.ime.input.StripMode
import com.shuddhatype.core.ime.layout.KeyAction
import com.shuddhatype.core.ime.layout.Layouts
import com.shuddhatype.core.ime.privacy.FieldKind
import com.shuddhatype.core.suggest.Shortcut
import org.junit.Test

/** What the keyboard does, key by key, in fields where nothing may be suggested, learned or sent. */
class KeyboardPrivacyTest {
    private val everythingOn = KeyboardSettings(translation = TranslationSettings(enabled = true, consentGiven = true))

    @Test
    fun `a secret field gets every key exactly as pressed`() {
        Fields.SECRET.forEach { field ->
            val rig = Rig().start(field, everythingOn, InputLanguage.NEPALI_ROMAN)
            rig.addShortcut(1, "ramro", "should never expand")
            rig.type("ramro ").key("1").key("2").key("3").key("4").type(" helo ")

            assertWithMessage("$field").that(rig.text).isEqualTo("ramro 1234 helo ")
            assertWithMessage("$field").that(rig.editor.composingText).isEmpty()
            assertWithMessage("$field").that(rig.requests).isEmpty()
            assertWithMessage("$field").that(rig.learned).isEmpty()
            assertWithMessage("$field").that(rig.usedShortcuts).isEmpty()
            assertWithMessage("$field").that(rig.state.strip.mode).isEqualTo(StripMode.PRIVATE)
            assertWithMessage("$field").that(rig.state.strip.items).isEmpty()
            assertWithMessage("$field").that(rig.state.voiceAllowed).isFalse()
            assertWithMessage("$field").that(rig.state.translationAllowed).isFalse()
            assertWithMessage("$field").that(rig.state.glideAllowed).isFalse()
        }
    }

    @Test
    fun `a text password field shows plain Latin keys with digits and no language key`() {
        val rig = Rig().start(Fields.PASSWORD, everythingOn, InputLanguage.NEPALI_DEVANAGARI)
        assertThat(rig.state.language).isEqualTo(InputLanguage.ENGLISH)
        assertThat(rig.state.layout.languageKey).isFalse()
        assertThat(rig.state.layout.numberRow).isTrue()
        assertThat(rig.state.layout.nepaliDigits).isFalse()
        rig.controller.onKey(KeyAction.NextLanguage)
        assertThat(rig.state.language).isEqualTo(InputLanguage.ENGLISH)
        assertThat(rig.languageChanges).isEmpty()
        val keys = Layouts.build(rig.state.layout).keys.mapNotNull { (it.action as? KeyAction.Input)?.text }
        assertThat(keys).containsAtLeast("q", "1", "0")
    }

    @Test
    fun `a PIN field shows the number pad and learns nothing`() {
        val rig = Rig().start(Fields.NUMBER_PIN, everythingOn).type("482913")
        assertThat(rig.text).isEqualTo("482913")
        assertThat(rig.state.layout.fieldKind).isEqualTo(FieldKind.NUMBER_PASSWORD)
        assertThat(rig.state.strip.mode).isEqualTo(StripMode.PRIVATE)
        assertThat(rig.learned).isEmpty()
        assertThat(rig.requests).isEmpty()
    }

    @Test
    fun `number phone and date fields type digits with no suggestions`() {
        listOf(Fields.NUMBER, Fields.PHONE, Fields.DATETIME).forEach { field ->
            val rig = Rig().start(field, everythingOn).type("9841234567")
            assertThat(rig.text).isEqualTo("9841234567")
            assertThat(rig.state.strip.mode).isEqualTo(StripMode.QUIET)
            assertThat(rig.learned).isEmpty()
            assertThat(rig.requests).isEmpty()
        }
    }

    @Test
    fun `an e-mail field starts in English and nothing typed there is suggested or learned`() {
        val rig = Rig().start(Fields.EMAIL, everythingOn, InputLanguage.NEPALI_ROMAN)
        assertThat(rig.state.language).isEqualTo(InputLanguage.ENGLISH)
        rig.type("ram").key("@").type("example").key(".").type("com ")
        assertThat(rig.text).isEqualTo("ram@example.com ")
        assertThat(rig.learned).isEmpty()
        assertThat(rig.requests).isEmpty()
        assertThat(rig.state.strip.mode).isEqualTo(StripMode.QUIET)
        assertThat(rig.state.voiceAllowed).isFalse()
        assertThat(rig.state.translationAllowed).isFalse()
        assertThat(rig.languageChanges).isEmpty()
    }

    @Test
    fun `a web address field corrects nothing`() {
        val rig = Rig().start(Fields.URI, everythingOn, InputLanguage.ENGLISH).type("helo").key(".").type("com ")
        assertThat(rig.text).isEqualTo("helo.com ")
        assertThat(rig.learned).isEmpty()
    }

    @Test
    fun `an e-mail address typed in an ordinary field is never learned`() {
        val rig = Rig().start(Fields.TEXT, everythingOn, InputLanguage.ENGLISH)
        rig.type("name").key("@").type("example").key(".").type("com hello ")
        rig.type("x")
        assertThat(rig.text).isEqualTo("name@example.com hello x")
        assertThat(rig.learnedWords).containsExactly("hello")
    }

    @Test
    fun `a web address typed in an ordinary field is never learned`() {
        val rig = Rig().start(Fields.TEXT, everythingOn, InputLanguage.ENGLISH)
        rig.type("example").key(".").type("com").key("/").type("help world ")
        rig.type("x")
        assertThat(rig.learnedWords).containsExactly("world")
    }

    @Test
    fun `codes and numbers typed in an ordinary field are never learned`() {
        val rig = Rig().start(Fields.TEXT, everythingOn, InputLanguage.ENGLISH)
        rig.type("otp ").key("4").key("8").key("2").key("9").type(" abc").key("1").key("2").type("x hello").key(".").space()
        assertThat(rig.text).isEqualTo("otp 4829 abc12x hello. ")
        assertThat(rig.learnedWords).containsExactly("otp", "hello")
        assertThat(rig.learnedWords.none { word -> word.any(Char::isDigit) }).isTrue()
    }

    @Test
    fun `a word that ends a sentence is learned`() {
        val rig = Rig().start(Fields.TEXT, everythingOn, InputLanguage.NEPALI_ROMAN).type("ghar").key("।").space()
        assertThat(rig.learnedWords).containsExactly("घर")
    }

    @Test
    fun `incognito mode keeps suggestions and learns nothing`() {
        val rig = Rig().start(Fields.TEXT, everythingOn.copy(incognito = true), InputLanguage.NEPALI_ROMAN)
        rig.type("ramro")
        assertThat(rig.stripTexts).contains("राम्रो")
        assertThat(rig.requests.last().personalization).isFalse()
        rig.type(" ghar ").type("nepal").pick("नेपाली").type("ma ")
        assertThat(rig.learned).isEmpty()
        assertThat(rig.state.privateMode).isTrue()
        assertThat(rig.state.voiceAllowed).isFalse()
        assertThat(rig.state.translationAllowed).isFalse()
    }

    @Test
    fun `a private browser tab is treated like incognito mode`() {
        val rig = Rig().start(Fields.PRIVATE_TAB, everythingOn, InputLanguage.ENGLISH).type("hello world ").type("x")
        assertThat(rig.learned).isEmpty()
        assertThat(rig.requests.all { !it.personalization }).isTrue()
    }

    @Test
    fun `a field that wants no suggestions still converts Roman Nepali by rule`() {
        val rig = Rig().start(Fields.NO_SUGGESTIONS, everythingOn, InputLanguage.NEPALI_ROMAN)
        rig.addShortcut(1, "ghar", "should never expand")
        rig.type("ghar ")
        assertThat(rig.text).isEqualTo("घर ")
        assertThat(rig.requests).isEmpty()
        assertThat(rig.stripTexts).isEmpty()
        assertThat(rig.learned).isEmpty()
        assertThat(rig.usedShortcuts).isEmpty()
    }

    @Test
    fun `moving from an ordinary field to a password field leaves nothing behind`() {
        val rig = Rig().start(Fields.TEXT, everythingOn, InputLanguage.NEPALI_ROMAN).type("ghar")
        assertThat(rig.stripTexts).isNotEmpty()
        rig.controller.onFinishInput()
        rig.start(Fields.PASSWORD, everythingOn, InputLanguage.NEPALI_ROMAN)
        assertThat(rig.state.strip.items).isEmpty()
        assertThat(rig.state.strip.mode).isEqualTo(StripMode.PRIVATE)
        val requestsBefore = rig.requests.size
        rig.type("secret ")
        assertThat(rig.requests).hasSize(requestsBefore)
        assertThat(rig.learned).isEmpty()
    }

    @Test
    fun `a saved snippet can be tapped into an e-mail or phone field but never into a secret one`() {
        val mail = Shortcut(5, "mero", "ram@example.com")
        val email = Rig().start(Fields.EMAIL, everythingOn)
        email.controller.onInsertSnippet(mail)
        assertThat(email.text).isEqualTo("ram@example.com")
        assertThat(email.usedShortcuts).containsExactly(5L)
        assertThat(email.learned).isEmpty()

        val phone = Rig().start(Fields.PHONE, everythingOn)
        phone.controller.onInsertSnippet(Shortcut(6, "ph", "9841234567"))
        assertThat(phone.text).isEqualTo("9841234567")

        Fields.SECRET.forEach { field ->
            val rig = Rig().start(field, everythingOn)
            rig.controller.onInsertSnippet(mail)
            assertWithMessage("$field").that(rig.text).isEmpty()
            assertWithMessage("$field").that(rig.usedShortcuts).isEmpty()
        }
    }

    @Test
    fun `a tapped snippet finishes the word in progress and is not learned`() {
        val rig = Rig().start(Fields.TEXT, everythingOn, InputLanguage.NEPALI_ROMAN).type("ghar")
        rig.controller.onInsertSnippet(Shortcut(9, "addr", " काठमाडौं-१०"))
        assertThat(rig.text).isEqualTo("घर काठमाडौं-१०")
        rig.type(" ma ")
        assertThat(rig.learnedWords).doesNotContain("काठमाडौं-१०")
    }

    @Test
    fun `before any field has focus the keyboard suggests and learns nothing`() {
        val rig = Rig()
        rig.type("hello ")
        assertThat(rig.text).isEqualTo("hello ")
        assertThat(rig.requests).isEmpty()
        assertThat(rig.learned).isEmpty()
    }
}
