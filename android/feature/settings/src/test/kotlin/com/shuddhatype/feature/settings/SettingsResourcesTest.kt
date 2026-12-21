package com.shuddhatype.feature.settings

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Test

/** What the settings module declares to Android, and that every message exists in both languages. */
class SettingsResourcesTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()

    private fun strings(path: String): Map<String, String> =
        Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(File(path).readText()).associate { it.groupValues[1] to it.groupValues[2] }

    private val english = strings("src/main/res/values/strings.xml")
    private val nepali = strings("src/main/res/values-ne/strings.xml")

    private fun placeholders(text: String): List<String> = Regex("""%\d+\$[ds]""").findAll(text).map { it.value }.sorted().toList()

    @Test
    fun `the settings module asks for no permission at all`() {
        assertThat(manifest).doesNotContain("<uses-permission")
    }

    @Test
    fun `the settings screen cannot be opened by other apps`() {
        assertThat(manifest).contains("""android:name=".SettingsActivity"""")
        assertThat(manifest).contains("""android:exported="false"""")
        assertThat(manifest).doesNotContain("""android:exported="true"""")
        // The actions the keyboard's tools row sends.
        assertThat(manifest).contains("com.shuddhatype.action.SETTINGS")
        assertThat(manifest).contains("com.shuddhatype.action.SHORTCUTS")
    }

    @Test
    fun `every message has a Nepali translation`() {
        assertThat(english.size).isAtLeast(100)
        assertThat(nepali.keys).isEqualTo(english.keys)
    }

    @Test
    fun `translations keep the same numbers and names filled in`() {
        english.forEach { (name, text) ->
            assertWithMessage(name).that(placeholders(nepali.getValue(name))).isEqualTo(placeholders(text))
        }
    }

    @Test
    fun `Nepali messages are written in Devanagari`() {
        // Messages that are a number pattern or a sample of what the user types stay as they are.
        val sameInBoth = setOf("settings_percent", "settings_shortcut_trigger_hint")
        nepali.forEach { (name, text) ->
            if (name in sameInBoth) {
                assertWithMessage(name).that(text).isEqualTo(english.getValue(name))
            } else {
                assertWithMessage(name).that(text.any { it in '\u0900'..'\u097F' }).isTrue()
            }
        }
    }

    @Test
    fun `no message would break the Android resource format`() {
        (english + nepali.mapKeys { "ne:" + it.key }).forEach { (name, text) ->
            // An unescaped apostrophe or a leading @ or ? is read by Android as markup.
            assertWithMessage(name).that(Regex("""(?<!\\)'""").containsMatchIn(text)).isFalse()
            assertWithMessage(name).that(text.startsWith("@") || text.startsWith("?")).isFalse()
        }
    }

    @Test
    fun `every page of the screen has a title`() {
        assertThat(SettingsPage.entries.map { it.name }).containsExactly(
            "HOME", "LANGUAGES", "TYPING", "APPEARANCE", "FEEDBACK", "VOICE", "SHORTCUTS", "TEMPLATES", "CONVERTER", "PRIVACY",
            "ABOUT",
        )
    }

    @Test
    fun `the Preeti page says what it does with the text and names both directions`() {
        assertThat(nepali.getValue("settings_home_converter")).isEqualTo("Preeti ↔ युनिकोड")
        assertThat(nepali.getValue("settings_converter_to_unicode")).isEqualTo("Preeti → युनिकोड")
        assertThat(nepali.getValue("settings_converter_to_preeti")).isEqualTo("युनिकोड → Preeti")
        // What a screen reader says in place of the arrows.
        assertThat(nepali.getValue("settings_converter_to_unicode_spoken")).doesNotContain("→")
        assertThat(nepali.getValue("settings_converter_to_preeti_spoken")).doesNotContain("→")
        // The promise for pasted documents: not saved, not sent.
        assertThat(nepali.getValue("settings_converter_privacy")).contains("सेभ हुँदैन")
        assertThat(nepali.getValue("settings_converter_privacy")).contains("फोनबाहिर जाँदैन")
        // The sample shown to explain what Preeti text looks like really is a word in Preeti.
        assertThat(nepali.getValue("settings_converter_to_unicode_note")).contains("g]kfn")
        assertThat(ConverterRules.convert(ConvertDirection.TO_UNICODE, "g]kfn").text).isEqualTo("नेपाल")
    }

    @Test
    fun `the About page names the developer and shows the website as plain text`() {
        assertThat(AboutInfo.DEVELOPER).isEqualTo("Prerak Multipurpose Pvt. Ltd.")
        assertThat(AboutInfo.WEBSITE).isEqualTo("www.prerakmultipurpose.com")
        // Text to read or copy, not a link the app follows: the app opens no web page itself.
        assertThat(AboutInfo.WEBSITE).doesNotContain("://")
        assertThat(nepali.getValue("settings_about_address")).isEqualTo("हेटौंडा-२, मकवानपुर, नेपाल")
        assertThat(nepali.getValue("settings_about_version")).isEqualTo("संस्करण %1\$s")
    }

    @Test
    fun `the About page credits the project the Preeti table comes from`() {
        // Its licence asks for the notice to be kept with every copy, and the app is a copy.
        for (credit in listOf(english, nepali).map { it.getValue("settings_about_preeti_credit") }) {
            assertThat(credit).contains("%1\$s")
            assertThat(credit).contains("%2\$s")
            assertThat(credit).contains("MIT")
        }
        assertThat(nepali.getValue("settings_about_section_credits")).isEqualTo("आभार")
    }

    @Test
    fun `the privacy promise says in plain words that nothing typed leaves the phone`() {
        val promise = nepali.getValue("settings_home_offline")
        assertThat(promise).contains("टाइप गरेको कुरा फोनबाहिर जाँदैन")
        assertThat(promise).contains("इन्टरनेट अनुमति छैन")
        assertThat(english.getValue("settings_home_offline")).contains("no internet permission")
        // And it is honest about the one thing that does leave: speech, through the phone's own service.
        assertThat(nepali.getValue("settings_privacy_voice")).contains("इन्टरनेट")
        assertThat(english.getValue("settings_privacy_voice")).contains("internet")
    }
}
