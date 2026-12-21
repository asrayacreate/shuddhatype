package com.shuddhatype.data.storage

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.common.AppearanceSettings
import com.shuddhatype.core.common.FeedbackSettings
import com.shuddhatype.core.common.HapticStrength
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.ThemeMode
import com.shuddhatype.core.common.TranslationDisplay
import com.shuddhatype.core.common.TranslationSettings
import com.shuddhatype.core.common.TypingSettings
import com.shuddhatype.core.common.VoiceSettings
import com.shuddhatype.data.storage.ShuddhaStorage.Companion.SETTINGS_FILE
import kotlinx.coroutines.flow.first
import org.junit.Test

class SettingsStorageTest : StorageTestBase() {

    /** Every field differs from its default, so a field that is not saved shows up as a failure. */
    private val changed = KeyboardSettings(
        enabledLanguages = setOf(InputLanguage.NEPALI_DEVANAGARI, InputLanguage.ENGLISH),
        lastLanguage = InputLanguage.ENGLISH,
        typing = TypingSettings(
            suggestionsEnabled = false,
            autoCorrectEnabled = false,
            learningEnabled = false,
            nextWordPrediction = false,
            glideTypingEnabled = false,
            showGlideTrail = false,
            doubleSpacePeriod = false,
            nepaliPurnaBiram = false,
            nepaliDigits = true,
            autoCapitalizeEnglish = false,
            shortcutsEnabled = false,
            amountInWords = false,
            respectLevels = false,
            spaceBarCursorControl = false,
        ),
        translation = TranslationSettings(
            enabled = true,
            consentGiven = true,
            targetLanguage = "hi",
            display = TranslationDisplay.REPLACE,
            instant = false,
        ),
        voice = VoiceSettings(language = InputLanguage.ENGLISH, preferOffline = true),
        appearance = AppearanceSettings(
            themeMode = ThemeMode.DARK,
            highContrast = true,
            heightScale = 1.2f,
            showNumberRow = false,
            keyBorders = false,
            showKeyHints = false,
            labelScale = 1.15f,
        ),
        feedback = FeedbackSettings(haptic = HapticStrength.STRONG, soundOn = true, soundVolume = 0.8f, keyPopup = false),
        incognito = true,
        onboardingDone = true,
    )

    @Test
    fun `the file defaults are the app defaults`() {
        assertThat(SettingsFile().toModel()).isEqualTo(KeyboardSettings())
        assertThat(KeyboardSettings().toFile()).isEqualTo(SettingsFile())
    }

    /** "name=value" of every field of a flat data class. */
    private fun fields(value: Any) = value.toString().substringAfter('(').substringBeforeLast(')').split(", ")

    @Test
    fun `the test settings really change every field`() {
        val defaults = KeyboardSettings()
        val sections = listOf(
            changed.typing to defaults.typing,
            changed.translation to defaults.translation,
            changed.voice to defaults.voice,
            changed.appearance to defaults.appearance,
            changed.feedback to defaults.feedback,
        )
        for ((mine, default) in sections) {
            for ((changedField, defaultField) in fields(mine).zip(fields(default))) {
                assertThat(changedField).isNotEqualTo(defaultField)
            }
        }
        assertThat(changed.enabledLanguages).isNotEqualTo(defaults.enabledLanguages)
        assertThat(changed.lastLanguage).isNotEqualTo(defaults.lastLanguage)
        assertThat(changed.incognito).isNotEqualTo(defaults.incognito)
        assertThat(changed.onboardingDone).isNotEqualTo(defaults.onboardingDone)
    }

    @Test
    fun `every field survives being written as JSON and read back`() {
        val json = StorageJson.encodeToString(SettingsFile.serializer(), changed.toFile())
        val readBack = StorageJson.decodeFromString(SettingsFile.serializer(), json).toModel()
        assertThat(readBack).isEqualTo(changed)
    }

    @Test
    fun `a new storage gives the defaults and writes nothing`() = storageTest {
        val storage = open()
        assertThat(storage.settings.settings.first()).isEqualTo(KeyboardSettings())
        assertThat(file(SETTINGS_FILE).exists()).isFalse()
    }

    @Test
    fun `changes are saved and still there after a restart`() = storageTest {
        open().settings.update { changed }
        assertThat(open().settings.settings.first()).isEqualTo(changed)
    }

    @Test
    fun `an update sees the stored value`() = storageTest {
        val storage = open()
        storage.settings.update { it.copy(incognito = true) }
        storage.settings.update { it.copy(appearance = it.appearance.copy(themeMode = ThemeMode.LIGHT)) }
        val settings = storage.settings.settings.first()
        assertThat(settings.incognito).isTrue()
        assertThat(settings.appearance.themeMode).isEqualTo(ThemeMode.LIGHT)
    }

    @Test
    fun `field names in the file stay the same between versions`() = storageTest {
        open().settings.update { changed }
        val text = raw(SETTINGS_FILE)
        val expected = listOf(
            "\"version\":2",
            "\"enabledLanguages\":[\"ENGLISH\",\"NEPALI_DEVANAGARI\"]",
            "\"lastLanguage\":\"ENGLISH\"",
            "\"themeMode\":\"DARK\"",
            "\"heightScale\":1.2",
            "\"haptic\":\"STRONG\"",
            "\"targetLanguage\":\"hi\"",
            "\"learningEnabled\":false",
            "\"incognito\":true",
            "\"onboardingDone\":true",
        )
        for (part in expected) assertThat(text).contains(part)
    }

    @Test
    fun `fields missing from an older file take their defaults`() = storageTest {
        writeRaw(SETTINGS_FILE, """{"version":1,"appearance":{"themeMode":"DARK"}}""")
        val expected = KeyboardSettings().let { it.copy(appearance = it.appearance.copy(themeMode = ThemeMode.DARK)) }
        assertThat(open().settings.settings.first()).isEqualTo(expected)
    }

    @Test
    fun `a file from the first version gets all three modes and the digit row once`() = storageTest {
        writeRaw(
            SETTINGS_FILE,
            """
            {"version":1,"enabledLanguages":["NEPALI_ROMAN","ENGLISH"],"lastLanguage":"ENGLISH",
             "appearance":{"themeMode":"DARK","showNumberRow":false},"incognito":true}
            """.trimIndent(),
        )
        val storage = open()
        val upgraded = storage.settings.settings.first()
        assertThat(upgraded.enabledLanguages).containsExactlyElementsIn(InputLanguage.entries)
        assertThat(upgraded.appearance.showNumberRow).isTrue()
        // Everything else the user had chosen is kept.
        assertThat(upgraded.lastLanguage).isEqualTo(InputLanguage.ENGLISH)
        assertThat(upgraded.appearance.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(upgraded.incognito).isTrue()

        // After the upgrade the user's own choices stand: switching these off again is kept.
        storage.settings.update {
            it.copy(
                enabledLanguages = setOf(InputLanguage.NEPALI_ROMAN, InputLanguage.ENGLISH),
                appearance = it.appearance.copy(showNumberRow = false),
            )
        }
        assertThat(raw(SETTINGS_FILE)).contains("\"version\":2")
        val reopened = open().settings.settings.first()
        assertThat(reopened.enabledLanguages).containsExactly(InputLanguage.NEPALI_ROMAN, InputLanguage.ENGLISH)
        assertThat(reopened.appearance.showNumberRow).isFalse()
    }

    @Test
    fun `unknown fields and unknown values do not break reading`() = storageTest {
        writeRaw(
            SETTINGS_FILE,
            """
            {"version":9,"futureOption":{"x":5},
             "enabledLanguages":["KLINGON","ENGLISH"],"lastLanguage":"KLINGON",
             "appearance":{"themeMode":"NEON","futureLook":true},
             "feedback":{"haptic":"EXTREME"},
             "translation":{"display":"HOLOGRAM"},
             "voice":{"language":"KLINGON"}}
            """.trimIndent(),
        )
        val settings = open().settings.settings.first()
        val defaults = KeyboardSettings()
        assertThat(settings.enabledLanguages).containsExactly(InputLanguage.ENGLISH)
        assertThat(settings.lastLanguage).isEqualTo(InputLanguage.ENGLISH)
        assertThat(settings.appearance.themeMode).isEqualTo(defaults.appearance.themeMode)
        assertThat(settings.feedback.haptic).isEqualTo(defaults.feedback.haptic)
        assertThat(settings.translation.display).isEqualTo(defaults.translation.display)
        assertThat(settings.voice.language).isEqualTo(defaults.voice.language)
    }

    @Test
    fun `values outside their range are pulled back in before they are written`() = storageTest {
        val storage = open()
        storage.settings.update {
            it.copy(
                appearance = it.appearance.copy(heightScale = 5f, labelScale = 0.1f),
                feedback = it.feedback.copy(soundVolume = -1f),
            )
        }
        val settings = open().settings.settings.first()
        assertThat(settings.appearance.heightScale).isEqualTo(AppearanceSettings.MAX_HEIGHT_SCALE)
        assertThat(settings.appearance.labelScale).isEqualTo(AppearanceSettings.MIN_LABEL_SCALE)
        assertThat(settings.feedback.soundVolume).isEqualTo(0f)
    }

    @Test
    fun `a number that is not a number becomes the default`() = storageTest {
        val storage = open()
        storage.settings.update { it.copy(appearance = it.appearance.copy(heightScale = Float.NaN)) }
        assertThat(storage.settings.settings.first().appearance.heightScale).isEqualTo(1.0f)
    }

    @Test
    fun `the translation language is always a plain language code`() = storageTest {
        val storage = open()
        storage.settings.update { it.copy(translation = it.translation.copy(targetLanguage = " NE ")) }
        assertThat(storage.settings.settings.first().translation.targetLanguage).isEqualTo("ne")

        storage.settings.update { it.copy(translation = it.translation.copy(targetLanguage = "../../secret text")) }
        assertThat(storage.settings.settings.first().translation.targetLanguage).isEqualTo("en")
        assertThat(raw(SETTINGS_FILE)).doesNotContain("secret")
    }

    @Test
    fun `there is always an enabled language and the last language is one of them`() = storageTest {
        val storage = open()
        storage.settings.update { it.copy(enabledLanguages = setOf(InputLanguage.ENGLISH), lastLanguage = InputLanguage.NEPALI_ROMAN) }
        assertThat(storage.settings.settings.first().lastLanguage).isEqualTo(InputLanguage.ENGLISH)

        storage.settings.update { it.copy(enabledLanguages = emptySet()) }
        assertThat(storage.settings.settings.first().enabledLanguages).isEqualTo(KeyboardSettings().enabledLanguages)
    }

    @Test
    fun `a damaged file is replaced by the defaults and can be used again`() = storageTest {
        writeRaw(SETTINGS_FILE, "{ this is not json")
        val storage = open()
        assertThat(storage.settings.settings.first()).isEqualTo(KeyboardSettings())

        storage.settings.update { it.copy(incognito = true) }
        assertThat(open().settings.settings.first().incognito).isTrue()
    }

    @Test
    fun `a file with a wrong kind of value is treated as damaged`() = storageTest {
        writeRaw(SETTINGS_FILE, """{"appearance":{"heightScale":"very tall"}}""")
        assertThat(open().settings.settings.first()).isEqualTo(KeyboardSettings())
    }

    @Test
    fun `reset returns to the defaults without showing the first-run setup again`() = storageTest {
        val storage = open()
        storage.settings.update { changed }
        storage.settings.resetToDefaults()
        assertThat(storage.settings.settings.first()).isEqualTo(KeyboardSettings(onboardingDone = true))

        storage.settings.resetToDefaults(keepOnboarding = false)
        assertThat(storage.settings.settings.first()).isEqualTo(KeyboardSettings())
    }
}
