package com.shuddhatype.feature.settings

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.shuddhatype.core.common.HapticStrength
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.ThemeMode
import com.shuddhatype.core.suggest.LearningEvent
import com.shuddhatype.data.storage.ShuddhaStorage
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The settings screen's actions against the real storage, writing real files in a temp folder. */
class SettingsControllerTest {
    @get:Rule
    val temp = TemporaryFolder()

    private var scope: CoroutineScope? = null

    private fun open(): Pair<SettingsController, ShuddhaStorage> {
        scope?.let { runBlocking { it.coroutineContext[Job]?.cancelAndJoin() } }
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = newScope
        val storage = ShuddhaStorage.create(File(temp.root, "shuddhatype"), newScope)
        return SettingsController(storage) to storage
    }

    @After
    fun close() {
        scope?.let { runBlocking { it.coroutineContext[Job]?.cancelAndJoin() } }
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    @Test
    fun `theme height haptics sound and language choices are kept after a restart`() = test {
        val (controller, _) = open()
        controller.update { settings ->
            SettingsRules.setLanguageEnabled(settings, InputLanguage.NEPALI_DEVANAGARI, true).copy(
                appearance = SettingsRules.withHeightScale(settings.appearance, 1.2f).copy(themeMode = ThemeMode.DARK, highContrast = true),
                feedback = settings.feedback.copy(haptic = HapticStrength.STRONG, soundOn = true),
            )
        }
        val (reopened, _) = open()
        val saved = reopened.settings.first()
        assertThat(saved.appearance.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(saved.appearance.highContrast).isTrue()
        assertThat(saved.appearance.heightScale).isWithin(0.0001f).of(1.2f)
        assertThat(saved.feedback.haptic).isEqualTo(HapticStrength.STRONG)
        assertThat(saved.feedback.soundOn).isTrue()
        assertThat(saved.enabledLanguages).contains(InputLanguage.NEPALI_DEVANAGARI)
    }

    @Test
    fun `practical details can be saved as shortcuts`() = test {
        val (controller, _) = open()
        val practical = mapOf(
            "mail" to "ram.sharma@example.com",
            "ph" to "9841234567",
            "addr" to "वडा नं. ४, काठमाडौं ४४६००",
            "dob" to "2055-04-12",
            "time" to "10:30 AM",
            "gm" to "शुभ प्रभात",
        )
        practical.forEach { (trigger, text) ->
            assertWithMessage(trigger).that(controller.saveShortcut(0, trigger, text)).isNull()
        }
        assertThat(controller.shortcuts.first().map { it.trigger }).containsExactlyElementsIn(practical.keys)
    }

    @Test
    fun `a shortcut named after a secret is refused and nothing is written`() = test {
        val (controller, _) = open()
        listOf("pw", "otp", "pin", "password", "mypassword").forEach { trigger ->
            assertWithMessage(trigger).that(controller.saveShortcut(0, trigger, "hunter2")).isEqualTo(ShortcutFormError.SECRET)
        }
        assertThat(controller.saveShortcut(0, "bank", "password: hunter2")).isEqualTo(ShortcutFormError.SECRET)
        assertThat(controller.shortcuts.first()).isEmpty()
    }

    @Test
    fun `a broken shortcut is refused before it reaches storage`() = test {
        val (controller, _) = open()
        assertThat(controller.saveShortcut(0, "", "text")).isEqualTo(ShortcutFormError.EMPTY_TRIGGER)
        assertThat(controller.saveShortcut(0, "two words", "text")).isEqualTo(ShortcutFormError.TRIGGER_HAS_SPACE)
        assertThat(controller.saveShortcut(0, "ok", " ")).isEqualTo(ShortcutFormError.EMPTY_EXPANSION)
        assertThat(controller.shortcuts.first()).isEmpty()
    }

    @Test
    fun `a shortcut can be changed and deleted`() = test {
        val (controller, _) = open()
        controller.saveShortcut(0, "addr", "पोखरा")
        val saved = controller.shortcuts.first().single()
        assertThat(controller.saveShortcut(saved.id, "addr", "काठमाडौं")).isNull()
        assertThat(controller.shortcuts.first().single().expansion).isEqualTo("काठमाडौं")
        controller.deleteShortcut(saved.id)
        assertThat(controller.shortcuts.first()).isEmpty()
    }

    @Test
    fun `clearing learned data forgets the words and keeps settings and shortcuts`() = test {
        val (controller, storage) = open()
        storage.personalModel.apply(listOf(LearningEvent.WordUsed("नमस्ते", 1_000), LearningEvent.WordUsed("घर", 1_000)))
        controller.saveShortcut(0, "gm", "शुभ प्रभात")
        controller.update { it.copy(incognito = true) }
        assertThat(controller.learnedWords.first()).isEqualTo(2)

        controller.clearLearnedData()

        assertThat(controller.learnedWords.first()).isEqualTo(0)
        assertThat(storage.personalModel.load().words).isEmpty()
        assertThat(controller.shortcuts.first()).hasSize(1)
        assertThat(controller.settings.first().incognito).isTrue()
    }

    @Test
    fun `a full reset empties everything and restores the defaults`() = test {
        val (controller, storage) = open()
        storage.personalModel.apply(listOf(LearningEvent.WordUsed("नमस्ते", 1_000)))
        controller.saveShortcut(0, "gm", "शुभ प्रभात")
        controller.update { it.copy(incognito = true, onboardingDone = true, appearance = it.appearance.copy(themeMode = ThemeMode.DARK)) }

        val result = controller.resetEverything()

        assertThat(result.learnedDataCleared).isTrue()
        assertThat(result.shortcutsCleared).isTrue()
        assertThat(result.settingsReset).isTrue()
        assertThat(controller.learnedWords.first()).isEqualTo(0)
        assertThat(controller.shortcuts.first()).isEmpty()
        // The user is not sent through set-up again.
        assertThat(controller.settings.first()).isEqualTo(KeyboardSettings(onboardingDone = true))
    }
}
