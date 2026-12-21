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
            "HOME", "LANGUAGES", "TYPING", "APPEARANCE", "FEEDBACK", "VOICE", "SHORTCUTS", "TEMPLATES", "PRIVACY",
        )
    }
}
