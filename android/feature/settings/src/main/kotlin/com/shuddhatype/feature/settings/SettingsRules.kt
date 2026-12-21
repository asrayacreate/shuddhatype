package com.shuddhatype.feature.settings

import com.shuddhatype.core.common.AppearanceSettings
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.ThemeMode
import com.shuddhatype.core.nepali.LetterTemplates
import com.shuddhatype.core.nepali.TemplateProblem
import com.shuddhatype.core.suggest.Shortcut
import com.shuddhatype.core.suggest.ShortcutError
import com.shuddhatype.data.storage.SaveShortcutResult
import com.shuddhatype.data.storage.SaveTemplateResult
import com.shuddhatype.data.storage.ShortcutRejection
import com.shuddhatype.data.storage.TemplateRejection
import kotlin.math.roundToInt

/** Why a shortcut cannot be saved, in terms the screen can explain. */
enum class ShortcutFormError {
    EMPTY_TRIGGER,
    TRIGGER_HAS_SPACE,
    TRIGGER_TOO_SHORT,
    TRIGGER_TOO_LONG,
    EMPTY_EXPANSION,
    EXPANSION_TOO_LONG,

    /** Named after a password, OTP or PIN, or holds one. */
    SECRET,

    /** The maximum number of shortcuts is already saved. */
    LIMIT,

    /** The phone could not write the file (for example, storage is full). */
    STORAGE,
}

/**
 * What the form says under a short name that typing cannot expand everywhere. Such a shortcut
 * is still saved: it can always be tapped in from the keyboard's tools row.
 */
enum class TriggerNote {
    /** Written in Devanagari: it is typed as one word only on the Devanagari keyboard. */
    DEVANAGARI_KEYBOARD_ONLY,

    /** Has a digit, a symbol or two scripts: no keyboard types it as one word. */
    TAP_ONLY,
}

/** Why a letter of the user's own cannot be saved, in terms the screen can explain. */
enum class TemplateFormError {
    NAME_TOO_SHORT,
    NAME_TOO_LONG,
    NAME_HAS_LINE_BREAK,
    BODY_EMPTY,
    BODY_TOO_LONG,

    /** Named after a password, OTP or PIN, or holds a labelled one. */
    SECRET,

    /** The maximum number of letters is already saved. */
    LIMIT,

    /** The phone could not write the file (for example, storage is full). */
    STORAGE,
}

/** The decisions behind the settings screen, kept free of UI so they are unit-tested. */
object SettingsRules {
    /**
     * The three colour buttons, in the order they stand: the phone's own choice first, because
     * it is what most people want and what a new keyboard starts with.
     */
    val THEME_BUTTONS: List<ThemeMode> = listOf(ThemeMode.SYSTEM, ThemeMode.DARK, ThemeMode.LIGHT)


    /**
     * Switches a typing language on or off. At least one language always stays on, and the
     * language the keyboard opens in is moved along if it was the one switched off.
     */
    fun setLanguageEnabled(settings: KeyboardSettings, language: InputLanguage, enabled: Boolean): KeyboardSettings {
        val wanted = if (enabled) settings.enabledLanguages + language else settings.enabledLanguages - language
        if (wanted.isEmpty()) return settings
        val changed = settings.copy(enabledLanguages = wanted)
        return if (changed.lastLanguage in wanted) changed else changed.copy(lastLanguage = changed.languageCycle.first())
    }

    /** True when [language] is the only one left, so its switch must not turn off. */
    fun isLastLanguage(settings: KeyboardSettings, language: InputLanguage): Boolean =
        settings.enabledLanguages.size == 1 && language in settings.enabledLanguages

    fun withHeightScale(appearance: AppearanceSettings, scale: Float): AppearanceSettings = appearance.copy(
        heightScale = snap(scale).coerceIn(AppearanceSettings.MIN_HEIGHT_SCALE, AppearanceSettings.MAX_HEIGHT_SCALE),
    )

    fun withLabelScale(appearance: AppearanceSettings, scale: Float): AppearanceSettings = appearance.copy(
        labelScale = snap(scale).coerceIn(AppearanceSettings.MIN_LABEL_SCALE, AppearanceSettings.MAX_LABEL_SCALE),
    )

    /** Key-sound volume, 0..1 in steps of five percent. */
    fun snapVolume(volume: Float): Float = snap(volume).coerceIn(0f, 1f)

    /** "100%" style label for a size slider. */
    fun percent(scale: Float): Int = (scale * 100).roundToInt()

    /** Sliders move in steps of five percent, so the same position always stores the same value. */
    private fun snap(scale: Float): Float = (scale * 20).roundToInt() / 20f

    /** Problems the form can show while the user is still typing. */
    fun checkShortcut(trigger: String, expansion: String): ShortcutFormError? = Shortcut.validate(trigger, expansion)?.toFormError()

    /**
     * Whether typing [trigger] and a space can expand it. The keyboard expands a whole word:
     * English letters on the Roman and English keyboards, Devanagari letters on the Devanagari
     * one. A digit or a symbol ends the word before it could match.
     */
    fun triggerNote(trigger: String): TriggerNote? {
        val name = Shortcut.normalizeTrigger(trigger)
        return when {
            name.isEmpty() -> null
            name.all { it in 'a'..'z' } -> null
            name.all(::isDevanagariLetter) -> TriggerNote.DEVANAGARI_KEYBOARD_ONLY
            else -> TriggerNote.TAP_ONLY
        }
    }

    /** A Devanagari letter or sign that is part of a word: not a digit, not । or ॥. */
    private fun isDevanagariLetter(c: Char): Boolean = c in '\u0900'..'\u097F' && c != '\u0964' && c != '\u0965' && c !in '\u0966'..'\u096F'

    /** What storage said about a save; null when it was saved. */
    fun errorOf(result: SaveShortcutResult): ShortcutFormError? = when (result) {
        is SaveShortcutResult.Saved -> null
        is SaveShortcutResult.Rejected -> when (val reason = result.reason) {
            is ShortcutRejection.Invalid -> reason.error.toFormError()
            ShortcutRejection.SensitiveContent -> ShortcutFormError.SECRET
            ShortcutRejection.LimitReached -> ShortcutFormError.LIMIT
        }
    }

    /** Problems with a letter that the form can show before anything is written. */
    fun checkTemplate(name: String, body: String): TemplateFormError? = LetterTemplates.check(name.trim(), body.trim())?.toFormError()

    /** What storage said about saving a letter; null when it was saved. */
    fun errorOf(result: SaveTemplateResult): TemplateFormError? = when (result) {
        is SaveTemplateResult.Saved -> null
        is SaveTemplateResult.Rejected -> when (val reason = result.reason) {
            is TemplateRejection.Invalid -> reason.problem.toFormError()
            TemplateRejection.SensitiveContent -> TemplateFormError.SECRET
            TemplateRejection.LimitReached -> TemplateFormError.LIMIT
        }
    }

    /** The first line of a letter that says something: what a list shows under its name. */
    fun firstLine(body: String): String = body.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()

    private fun TemplateProblem.toFormError(): TemplateFormError = when (this) {
        TemplateProblem.NAME_TOO_SHORT -> TemplateFormError.NAME_TOO_SHORT
        TemplateProblem.NAME_TOO_LONG -> TemplateFormError.NAME_TOO_LONG
        TemplateProblem.NAME_HAS_LINE_BREAK -> TemplateFormError.NAME_HAS_LINE_BREAK
        TemplateProblem.BODY_EMPTY -> TemplateFormError.BODY_EMPTY
        TemplateProblem.BODY_TOO_LONG -> TemplateFormError.BODY_TOO_LONG
    }

    private fun ShortcutError.toFormError(): ShortcutFormError = when (this) {
        ShortcutError.EMPTY_TRIGGER -> ShortcutFormError.EMPTY_TRIGGER
        ShortcutError.TRIGGER_HAS_SPACE -> ShortcutFormError.TRIGGER_HAS_SPACE
        ShortcutError.TRIGGER_TOO_SHORT -> ShortcutFormError.TRIGGER_TOO_SHORT
        ShortcutError.TRIGGER_TOO_LONG -> ShortcutFormError.TRIGGER_TOO_LONG
        ShortcutError.EMPTY_EXPANSION -> ShortcutFormError.EMPTY_EXPANSION
        ShortcutError.EXPANSION_TOO_LONG -> ShortcutFormError.EXPANSION_TOO_LONG
    }
}
