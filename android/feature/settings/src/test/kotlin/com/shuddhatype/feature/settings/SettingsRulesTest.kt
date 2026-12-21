package com.shuddhatype.feature.settings

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.common.AppearanceSettings
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.ThemeMode
import com.shuddhatype.core.nepali.LetterTemplates
import com.shuddhatype.core.nepali.TemplateProblem
import com.shuddhatype.core.suggest.ShortcutError
import com.shuddhatype.data.storage.SaveShortcutResult
import com.shuddhatype.data.storage.SaveTemplateResult
import com.shuddhatype.data.storage.ShortcutRejection
import com.shuddhatype.data.storage.TemplateRejection
import org.junit.Test

class SettingsRulesTest {
    private val both = KeyboardSettings(
        enabledLanguages = setOf(InputLanguage.NEPALI_ROMAN, InputLanguage.ENGLISH),
        lastLanguage = InputLanguage.NEPALI_ROMAN,
    )

    @Test
    fun `the look is chosen with three buttons, the phone's own choice first`() {
        assertThat(SettingsRules.THEME_BUTTONS).containsExactly(ThemeMode.SYSTEM, ThemeMode.DARK, ThemeMode.LIGHT).inOrder()
        assertThat(SettingsRules.THEME_BUTTONS).containsExactlyElementsIn(ThemeMode.entries)
        assertThat(SettingsRules.THEME_BUTTONS.first()).isEqualTo(AppearanceSettings().themeMode)
    }

    @Test
    fun `a language can be switched on`() {
        val changed = SettingsRules.setLanguageEnabled(both, InputLanguage.NEPALI_DEVANAGARI, true)
        assertThat(changed.enabledLanguages).containsExactlyElementsIn(InputLanguage.entries)
        assertThat(changed.lastLanguage).isEqualTo(InputLanguage.NEPALI_ROMAN)
    }

    @Test
    fun `switching off the language in use moves the keyboard to one that is still on`() {
        val changed = SettingsRules.setLanguageEnabled(both, InputLanguage.NEPALI_ROMAN, false)
        assertThat(changed.enabledLanguages).containsExactly(InputLanguage.ENGLISH)
        assertThat(changed.lastLanguage).isEqualTo(InputLanguage.ENGLISH)
    }

    @Test
    fun `the last language cannot be switched off`() {
        val onlyEnglish = SettingsRules.setLanguageEnabled(both, InputLanguage.NEPALI_ROMAN, false)
        assertThat(SettingsRules.isLastLanguage(onlyEnglish, InputLanguage.ENGLISH)).isTrue()
        assertThat(SettingsRules.setLanguageEnabled(onlyEnglish, InputLanguage.ENGLISH, false)).isEqualTo(onlyEnglish)
        assertThat(SettingsRules.isLastLanguage(both, InputLanguage.ENGLISH)).isFalse()
    }

    @Test
    fun `switching a language on twice changes nothing`() {
        assertThat(SettingsRules.setLanguageEnabled(both, InputLanguage.ENGLISH, true)).isEqualTo(both)
    }

    @Test
    fun `sizes snap to five percent and stay inside their limits`() {
        val base = AppearanceSettings()
        assertThat(SettingsRules.withHeightScale(base, 1.12f).heightScale).isWithin(0.0001f).of(1.10f)
        assertThat(SettingsRules.withHeightScale(base, 1.13f).heightScale).isWithin(0.0001f).of(1.15f)
        assertThat(SettingsRules.withHeightScale(base, 5f).heightScale).isEqualTo(AppearanceSettings.MAX_HEIGHT_SCALE)
        assertThat(SettingsRules.withHeightScale(base, 0f).heightScale).isEqualTo(AppearanceSettings.MIN_HEIGHT_SCALE)
        assertThat(SettingsRules.withLabelScale(base, 9f).labelScale).isEqualTo(AppearanceSettings.MAX_LABEL_SCALE)
        assertThat(SettingsRules.withLabelScale(base, 0.1f).labelScale).isEqualTo(AppearanceSettings.MIN_LABEL_SCALE)
        assertThat(SettingsRules.snapVolume(0.32f)).isWithin(0.0001f).of(0.30f)
        assertThat(SettingsRules.snapVolume(7f)).isEqualTo(1f)
        assertThat(SettingsRules.snapVolume(-1f)).isEqualTo(0f)
        assertThat(SettingsRules.percent(1.15f)).isEqualTo(115)
        assertThat(SettingsRules.percent(0.8f)).isEqualTo(80)
    }

    @Test
    fun `the form explains what is wrong with a shortcut`() {
        assertThat(SettingsRules.checkShortcut("", "text")).isEqualTo(ShortcutFormError.EMPTY_TRIGGER)
        assertThat(SettingsRules.checkShortcut("two words", "text")).isEqualTo(ShortcutFormError.TRIGGER_HAS_SPACE)
        assertThat(SettingsRules.checkShortcut("x".repeat(40), "text")).isEqualTo(ShortcutFormError.TRIGGER_TOO_LONG)
        assertThat(SettingsRules.checkShortcut("addr", "  ")).isEqualTo(ShortcutFormError.EMPTY_EXPANSION)
        assertThat(SettingsRules.checkShortcut("addr", "x".repeat(5000))).isEqualTo(ShortcutFormError.EXPANSION_TOO_LONG)
        assertThat(SettingsRules.checkShortcut("addr", "काठमाडौं")).isNull()
    }

    @Test
    fun `every answer from storage has a message`() {
        assertThat(SettingsRules.errorOf(SaveShortcutResult.Saved(3))).isNull()
        assertThat(SettingsRules.errorOf(SaveShortcutResult.Rejected(ShortcutRejection.SensitiveContent))).isEqualTo(ShortcutFormError.SECRET)
        assertThat(SettingsRules.errorOf(SaveShortcutResult.Rejected(ShortcutRejection.LimitReached))).isEqualTo(ShortcutFormError.LIMIT)
        ShortcutError.entries.forEach { error ->
            val mapped = SettingsRules.errorOf(SaveShortcutResult.Rejected(ShortcutRejection.Invalid(error)))
            assertThat(mapped?.name).isEqualTo(error.name)
        }
    }

    @Test
    fun `the form explains what is wrong with a letter`() {
        assertThat(SettingsRules.checkTemplate("काम सम्पन्न पत्र", "श्रीमान् [नाम] ज्यू,")).isNull()
        assertThat(SettingsRules.checkTemplate("क", "बेहोरा")).isEqualTo(TemplateFormError.NAME_TOO_SHORT)
        assertThat(SettingsRules.checkTemplate("  क  ", "बेहोरा")).isEqualTo(TemplateFormError.NAME_TOO_SHORT)
        assertThat(SettingsRules.checkTemplate("क".repeat(LetterTemplates.MAX_NAME + 1), "बेहोरा")).isEqualTo(TemplateFormError.NAME_TOO_LONG)
        assertThat(SettingsRules.checkTemplate("दुई\nलहर", "बेहोरा")).isEqualTo(TemplateFormError.NAME_HAS_LINE_BREAK)
        assertThat(SettingsRules.checkTemplate("निवेदन", "  \n ")).isEqualTo(TemplateFormError.BODY_EMPTY)
        assertThat(SettingsRules.checkTemplate("निवेदन", "क".repeat(LetterTemplates.MAX_BODY + 1))).isEqualTo(TemplateFormError.BODY_TOO_LONG)
        // Exactly at the limits is fine.
        assertThat(SettingsRules.checkTemplate("क".repeat(LetterTemplates.MAX_NAME), "क".repeat(LetterTemplates.MAX_BODY))).isNull()
    }

    @Test
    fun `every answer from storage about a letter has a message`() {
        assertThat(SettingsRules.errorOf(SaveTemplateResult.Saved(1))).isNull()
        assertThat(SettingsRules.errorOf(SaveTemplateResult.Rejected(TemplateRejection.SensitiveContent))).isEqualTo(TemplateFormError.SECRET)
        assertThat(SettingsRules.errorOf(SaveTemplateResult.Rejected(TemplateRejection.LimitReached))).isEqualTo(TemplateFormError.LIMIT)
        TemplateProblem.entries.forEach { problem ->
            val mapped = SettingsRules.errorOf(SaveTemplateResult.Rejected(TemplateRejection.Invalid(problem)))
            assertThat(mapped?.name).isEqualTo(problem.name)
        }
    }

    @Test
    fun `a list shows the first line of a letter that says something`() {
        assertThat(SettingsRules.firstLine("श्रीमान् [पद] ज्यू,\n[कार्यालयको नाम]")).isEqualTo("श्रीमान् [पद] ज्यू,")
        assertThat(SettingsRules.firstLine("\n\n   मिति: [मिति]  \nबाँकी")).isEqualTo("मिति: [मिति]")
        assertThat(SettingsRules.firstLine("")).isEmpty()
        assertThat(SettingsRules.firstLine(" \n ")).isEmpty()
        LetterTemplates.BUILT_IN.forEach { assertThat(SettingsRules.firstLine(it.body)).isNotEmpty() }
    }

    @Test
    fun `a short name needs two letters`() {
        assertThat(SettingsRules.checkShortcut("pp", "Prerak Multipurpose")).isNull()
        assertThat(SettingsRules.checkShortcut("p", "Prerak Multipurpose")).isEqualTo(ShortcutFormError.TRIGGER_TOO_SHORT)
        assertThat(SettingsRules.checkShortcut("म", "मेरो नाम")).isEqualTo(ShortcutFormError.TRIGGER_TOO_SHORT)
    }

    @Test
    fun `the form says when typing cannot expand a name`() {
        // English letters: typed as one word on the Roman and the English keyboard.
        listOf("pp", "addr", "GM", " ty ").forEach { assertThat(SettingsRules.triggerNote(it)).isNull() }
        assertThat(SettingsRules.triggerNote("")).isNull()
        // Devanagari: one word on the Devanagari keyboard only.
        listOf("ठे", "ठेगाना", "श्री").forEach {
            assertThat(SettingsRules.triggerNote(it)).isEqualTo(TriggerNote.DEVANAGARI_KEYBOARD_ONLY)
        }
        // A digit or a symbol ends the word, and no keyboard types two scripts as one word.
        listOf("a1", "ph2", "e-mail", "ठे1", "ghaर", "१२", "a.b").forEach {
            assertThat(SettingsRules.triggerNote(it)).isEqualTo(TriggerNote.TAP_ONLY)
        }
    }
}
