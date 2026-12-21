package com.shuddhatype.data.storage

import androidx.datastore.core.DataStore
import com.shuddhatype.core.common.AppearanceSettings
import com.shuddhatype.core.common.FeedbackSettings
import com.shuddhatype.core.common.HapticStrength
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.SafeLog
import com.shuddhatype.core.common.SettingsRepository
import com.shuddhatype.core.common.ThemeMode
import com.shuddhatype.core.common.TranslationDisplay
import com.shuddhatype.core.common.TranslationSettings
import com.shuddhatype.core.common.TypingSettings
import com.shuddhatype.core.common.VoiceSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import java.io.IOException

/*
 * The settings file. It mirrors KeyboardSettings field by field, but as its own classes so the
 * file format does not change by accident when the in-memory model is refactored. Defaults come
 * from KeyboardSettings itself, so there is one place that defines them. Enums are stored by
 * name and read leniently: a value this version does not know falls back to the default.
 *
 * Settings hold switches, numbers and language codes only. No typed text is ever stored here.
 */

private val DEFAULTS = KeyboardSettings()

/**
 * 1: two typing modes switched on, no digit row.
 * 2: the classic ShuddhaType keyboard: the mode key steps through all three modes and the digit
 *    row is shown. A version 1 file is moved to this starting point once, see [upgraded].
 */
internal const val SETTINGS_VERSION = 2

@Serializable
internal data class SettingsFile(
    val version: Int = SETTINGS_VERSION,
    val enabledLanguages: List<String> = languageNames(DEFAULTS.enabledLanguages),
    val lastLanguage: String = DEFAULTS.lastLanguage.name,
    val typing: TypingFile = TypingFile(),
    val translation: TranslationFile = TranslationFile(),
    val voice: VoiceFile = VoiceFile(),
    val appearance: AppearanceFile = AppearanceFile(),
    val feedback: FeedbackFile = FeedbackFile(),
    val incognito: Boolean = DEFAULTS.incognito,
    val onboardingDone: Boolean = DEFAULTS.onboardingDone,
)

@Serializable
internal data class TypingFile(
    val suggestionsEnabled: Boolean = DEFAULTS.typing.suggestionsEnabled,
    val autoCorrectEnabled: Boolean = DEFAULTS.typing.autoCorrectEnabled,
    val learningEnabled: Boolean = DEFAULTS.typing.learningEnabled,
    val nextWordPrediction: Boolean = DEFAULTS.typing.nextWordPrediction,
    val glideTypingEnabled: Boolean = DEFAULTS.typing.glideTypingEnabled,
    val showGlideTrail: Boolean = DEFAULTS.typing.showGlideTrail,
    val doubleSpacePeriod: Boolean = DEFAULTS.typing.doubleSpacePeriod,
    val nepaliPurnaBiram: Boolean = DEFAULTS.typing.nepaliPurnaBiram,
    val nepaliDigits: Boolean = DEFAULTS.typing.nepaliDigits,
    val autoCapitalizeEnglish: Boolean = DEFAULTS.typing.autoCapitalizeEnglish,
    val shortcutsEnabled: Boolean = DEFAULTS.typing.shortcutsEnabled,
    val amountInWords: Boolean = DEFAULTS.typing.amountInWords,
    val respectLevels: Boolean = DEFAULTS.typing.respectLevels,
    val spaceBarCursorControl: Boolean = DEFAULTS.typing.spaceBarCursorControl,
)

@Serializable
internal data class TranslationFile(
    val enabled: Boolean = DEFAULTS.translation.enabled,
    val consentGiven: Boolean = DEFAULTS.translation.consentGiven,
    val targetLanguage: String = DEFAULTS.translation.targetLanguage,
    val display: String = DEFAULTS.translation.display.name,
    val instant: Boolean = DEFAULTS.translation.instant,
)

@Serializable
internal data class VoiceFile(
    val language: String = DEFAULTS.voice.language.name,
    val preferOffline: Boolean = DEFAULTS.voice.preferOffline,
)

@Serializable
internal data class AppearanceFile(
    val themeMode: String = DEFAULTS.appearance.themeMode.name,
    val highContrast: Boolean = DEFAULTS.appearance.highContrast,
    val heightScale: Float = DEFAULTS.appearance.heightScale,
    val showNumberRow: Boolean = DEFAULTS.appearance.showNumberRow,
    val keyBorders: Boolean = DEFAULTS.appearance.keyBorders,
    val showKeyHints: Boolean = DEFAULTS.appearance.showKeyHints,
    val labelScale: Float = DEFAULTS.appearance.labelScale,
)

@Serializable
internal data class FeedbackFile(
    val haptic: String = DEFAULTS.feedback.haptic.name,
    val soundOn: Boolean = DEFAULTS.feedback.soundOn,
    val soundVolume: Float = DEFAULTS.feedback.soundVolume,
    val keyPopup: Boolean = DEFAULTS.feedback.keyPopup,
)

/**
 * Brings a file written by an older version of the app up to date. It runs every time the file
 * is read and costs nothing once the file has been written again, which stores the new version.
 * From then on whatever the user switches off stays off.
 */
internal fun SettingsFile.upgraded(): SettingsFile {
    if (version >= SETTINGS_VERSION) return this
    return copy(
        version = SETTINGS_VERSION,
        enabledLanguages = (enabledLanguages + InputLanguage.NEPALI_DEVANAGARI.name).distinct(),
        appearance = appearance.copy(showNumberRow = true),
    )
}

/** Languages in the fixed order of the enum, so the same settings always give the same file. */
private fun languageNames(languages: Set<InputLanguage>): List<String> =
    InputLanguage.entries.filter { it in languages }.map { it.name }

private inline fun <reified E : Enum<E>> enumOr(name: String, fallback: E): E =
    enumValues<E>().firstOrNull { it.name == name } ?: fallback

private fun Float.clampOr(min: Float, max: Float, fallback: Float): Float =
    if (isFinite()) coerceIn(min, max) else fallback

private val LANGUAGE_CODE = Regex("[a-z]{2,3}(-[a-z0-9]{2,8})?")

private fun cleanLanguageCode(raw: String): String {
    val code = raw.trim().lowercase()
    return if (LANGUAGE_CODE.matches(code)) code else DEFAULTS.translation.targetLanguage
}

/** Brings every value into its allowed range. Applied both when reading and before writing. */
internal fun KeyboardSettings.sanitized(): KeyboardSettings {
    val languages = enabledLanguages.ifEmpty { DEFAULTS.enabledLanguages }
    return copy(
        enabledLanguages = languages,
        lastLanguage = if (lastLanguage in languages) lastLanguage else InputLanguage.entries.first { it in languages },
        translation = translation.copy(targetLanguage = cleanLanguageCode(translation.targetLanguage)),
        appearance = appearance.copy(
            heightScale = appearance.heightScale.clampOr(
                AppearanceSettings.MIN_HEIGHT_SCALE, AppearanceSettings.MAX_HEIGHT_SCALE, DEFAULTS.appearance.heightScale,
            ),
            labelScale = appearance.labelScale.clampOr(
                AppearanceSettings.MIN_LABEL_SCALE, AppearanceSettings.MAX_LABEL_SCALE, DEFAULTS.appearance.labelScale,
            ),
        ),
        feedback = feedback.copy(soundVolume = feedback.soundVolume.clampOr(0f, 1f, DEFAULTS.feedback.soundVolume)),
    )
}

internal fun KeyboardSettings.toFile(): SettingsFile = SettingsFile(
    version = SETTINGS_VERSION,
    enabledLanguages = languageNames(enabledLanguages),
    lastLanguage = lastLanguage.name,
    typing = TypingFile(
        suggestionsEnabled = typing.suggestionsEnabled,
        autoCorrectEnabled = typing.autoCorrectEnabled,
        learningEnabled = typing.learningEnabled,
        nextWordPrediction = typing.nextWordPrediction,
        glideTypingEnabled = typing.glideTypingEnabled,
        showGlideTrail = typing.showGlideTrail,
        doubleSpacePeriod = typing.doubleSpacePeriod,
        nepaliPurnaBiram = typing.nepaliPurnaBiram,
        nepaliDigits = typing.nepaliDigits,
        autoCapitalizeEnglish = typing.autoCapitalizeEnglish,
        shortcutsEnabled = typing.shortcutsEnabled,
        amountInWords = typing.amountInWords,
        respectLevels = typing.respectLevels,
        spaceBarCursorControl = typing.spaceBarCursorControl,
    ),
    translation = TranslationFile(
        enabled = translation.enabled,
        consentGiven = translation.consentGiven,
        targetLanguage = translation.targetLanguage,
        display = translation.display.name,
        instant = translation.instant,
    ),
    voice = VoiceFile(language = voice.language.name, preferOffline = voice.preferOffline),
    appearance = AppearanceFile(
        themeMode = appearance.themeMode.name,
        highContrast = appearance.highContrast,
        heightScale = appearance.heightScale,
        showNumberRow = appearance.showNumberRow,
        keyBorders = appearance.keyBorders,
        showKeyHints = appearance.showKeyHints,
        labelScale = appearance.labelScale,
    ),
    feedback = FeedbackFile(
        haptic = feedback.haptic.name,
        soundOn = feedback.soundOn,
        soundVolume = feedback.soundVolume,
        keyPopup = feedback.keyPopup,
    ),
    incognito = incognito,
    onboardingDone = onboardingDone,
)

internal fun SettingsFile.toModel(): KeyboardSettings = upgraded().readModel()

private fun SettingsFile.readModel(): KeyboardSettings = KeyboardSettings(
    enabledLanguages = enabledLanguages.mapNotNull(InputLanguage::fromName).toSet(),
    lastLanguage = InputLanguage.fromName(lastLanguage) ?: DEFAULTS.lastLanguage,
    typing = TypingSettings(
        suggestionsEnabled = typing.suggestionsEnabled,
        autoCorrectEnabled = typing.autoCorrectEnabled,
        learningEnabled = typing.learningEnabled,
        nextWordPrediction = typing.nextWordPrediction,
        glideTypingEnabled = typing.glideTypingEnabled,
        showGlideTrail = typing.showGlideTrail,
        doubleSpacePeriod = typing.doubleSpacePeriod,
        nepaliPurnaBiram = typing.nepaliPurnaBiram,
        nepaliDigits = typing.nepaliDigits,
        autoCapitalizeEnglish = typing.autoCapitalizeEnglish,
        shortcutsEnabled = typing.shortcutsEnabled,
        amountInWords = typing.amountInWords,
        respectLevels = typing.respectLevels,
        spaceBarCursorControl = typing.spaceBarCursorControl,
    ),
    translation = TranslationSettings(
        enabled = translation.enabled,
        consentGiven = translation.consentGiven,
        targetLanguage = translation.targetLanguage,
        display = enumOr(translation.display, DEFAULTS.translation.display),
        instant = translation.instant,
    ),
    voice = VoiceSettings(
        language = InputLanguage.fromName(voice.language) ?: DEFAULTS.voice.language,
        preferOffline = voice.preferOffline,
    ),
    appearance = AppearanceSettings(
        themeMode = enumOr<ThemeMode>(appearance.themeMode, DEFAULTS.appearance.themeMode),
        highContrast = appearance.highContrast,
        heightScale = appearance.heightScale,
        showNumberRow = appearance.showNumberRow,
        keyBorders = appearance.keyBorders,
        showKeyHints = appearance.showKeyHints,
        labelScale = appearance.labelScale,
    ),
    feedback = FeedbackSettings(
        haptic = enumOr<HapticStrength>(feedback.haptic, DEFAULTS.feedback.haptic),
        soundOn = feedback.soundOn,
        soundVolume = feedback.soundVolume,
        keyPopup = feedback.keyPopup,
    ),
    incognito = incognito,
    onboardingDone = onboardingDone,
).sanitized()

/** [SettingsRepository] kept in one app-private JSON file. Safe to call from any thread. */
class FileSettingsRepository internal constructor(
    private val store: DataStore<SettingsFile>,
) : SettingsRepository {

    /** Emits the current settings, then every change. If the file cannot be read, the defaults. */
    override val settings: Flow<KeyboardSettings> = store.data
        .catch { error ->
            if (error !is IOException) throw error
            SafeLog.w(TAG, error) { "Reading settings failed; using defaults" }
            emit(SettingsFile())
        }
        .map { it.toModel() }
        .distinctUntilChanged()

    override suspend fun update(transform: (KeyboardSettings) -> KeyboardSettings) {
        store.updateData { transform(it.toModel()).sanitized().toFile() }
    }

    /**
     * Puts every setting back to its default. The first-run setup is not shown again unless
     * [keepOnboarding] is false.
     */
    suspend fun resetToDefaults(keepOnboarding: Boolean = true) {
        store.updateData { current ->
            SettingsFile(onboardingDone = if (keepOnboarding) current.onboardingDone else DEFAULTS.onboardingDone)
        }
    }

    private companion object {
        const val TAG = "SettingsStorage"
    }
}
