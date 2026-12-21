package com.shuddhatype.data.storage

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.ThemeMode
import com.shuddhatype.core.suggest.LearningEvent.BigramUsed
import com.shuddhatype.core.suggest.LearningEvent.WordUsed
import com.shuddhatype.core.suggest.PersonalSnapshot
import com.shuddhatype.core.suggest.Shortcut
import com.shuddhatype.data.storage.ShuddhaStorage.Companion.EMOJI_FILE
import com.shuddhatype.data.storage.ShuddhaStorage.Companion.PERSONAL_MODEL_FILE
import com.shuddhatype.data.storage.ShuddhaStorage.Companion.SETTINGS_FILE
import com.shuddhatype.data.storage.ShuddhaStorage.Companion.SHORTCUTS_FILE
import com.shuddhatype.data.storage.ShuddhaStorage.Companion.TEMPLATES_FILE
import kotlinx.coroutines.flow.first
import org.junit.Test

class ShuddhaStorageTest : StorageTestBase() {

    private suspend fun fill(storage: ShuddhaStorage) {
        storage.settings.update {
            it.copy(onboardingDone = true, incognito = true, appearance = it.appearance.copy(themeMode = ThemeMode.DARK))
        }
        storage.personalModel.apply(listOf(WordUsed("सिकेकोशब्द", 900), BigramUsed("मेरो", "सिकेकोशब्द", 900)))
        storage.shortcuts.upsert(Shortcut(trigger = "addr", expansion = "मेरोठेगाना, काठमाडौं"))
        storage.templates.save(0, "मेरोपत्र", "श्रीमान् [नाम] ज्यू, मेरोबेहोरा")
        storage.recentEmoji.recordUse("🙏")
    }

    @Test
    fun `erasing learned data keeps settings and shortcuts`() = storageTest {
        val storage = open()
        fill(storage)

        storage.clearLearnedData()

        assertThat(storage.personalModel.load()).isEqualTo(PersonalSnapshot())
        assertThat(raw(PERSONAL_MODEL_FILE)).doesNotContain("सिकेकोशब्द")
        // Which emoji a person uses is picked up from use too, so it goes with the learned words.
        assertThat(storage.recentEmoji.recent.first()).isEmpty()
        assertThat(raw(EMOJI_FILE)).doesNotContain("🙏")
        assertThat(storage.shortcuts.shortcuts.first()).hasSize(1)
        assertThat(storage.templates.templates.first()).hasSize(1)
        assertThat(storage.settings.settings.first().appearance.themeMode).isEqualTo(ThemeMode.DARK)
    }

    @Test
    fun `one reset erases learned data and shortcuts and restores the default settings`() = storageTest {
        val storage = open()
        fill(storage)

        val result = storage.resetEverything()

        assertThat(result).isEqualTo(
            ResetResult(learnedDataCleared = true, shortcutsCleared = true, templatesCleared = true, settingsReset = true),
        )
        assertThat(result.complete).isTrue()
        assertThat(storage.personalModel.load()).isEqualTo(PersonalSnapshot())
        assertThat(storage.shortcuts.shortcuts.first()).isEmpty()
        assertThat(storage.templates.templates.first()).isEmpty()
        assertThat(storage.recentEmoji.recent.first()).isEmpty()
        assertThat(storage.settings.settings.first()).isEqualTo(KeyboardSettings(onboardingDone = true))
        for (name in listOf(SETTINGS_FILE, PERSONAL_MODEL_FILE, SHORTCUTS_FILE, TEMPLATES_FILE, EMOJI_FILE)) {
            assertThat(raw(name)).doesNotContain("🙏")
            assertThat(raw(name)).doesNotContain("सिकेकोशब्द")
            assertThat(raw(name)).doesNotContain("मेरोठेगाना")
            assertThat(raw(name)).doesNotContain("मेरोबेहोरा")
        }
    }

    @Test
    fun `nothing comes back after a reset and a restart`() = storageTest {
        fill(open())
        open().resetEverything(keepOnboarding = false)

        val storage = open()
        assertThat(storage.personalModel.load()).isEqualTo(PersonalSnapshot())
        assertThat(storage.shortcuts.shortcuts.first()).isEmpty()
        assertThat(storage.templates.templates.first()).isEmpty()
        assertThat(storage.recentEmoji.recent.first()).isEmpty()
        assertThat(storage.settings.settings.first()).isEqualTo(KeyboardSettings())
    }

    @Test
    fun `only the five storage files are created, inside the storage folder`() = storageTest {
        assertThat(dir.exists()).isFalse()
        val storage = open()
        fill(storage)
        storage.resetEverything()
        fill(storage)
        close()

        assertThat(dir.list()!!.toList())
            .containsExactly(SETTINGS_FILE, PERSONAL_MODEL_FILE, SHORTCUTS_FILE, TEMPLATES_FILE, EMOJI_FILE)
        assertThat(temp.root.list()!!.toList()).containsExactly(dir.name)
    }
}
