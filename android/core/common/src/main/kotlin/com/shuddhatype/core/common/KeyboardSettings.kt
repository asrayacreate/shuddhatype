package com.shuddhatype.core.common

import kotlinx.coroutines.flow.Flow

/** Snapshot of every user preference. Immutable: changes go through [SettingsRepository.update]. */
data class KeyboardSettings(
    /** The modes the mode key steps through. All three by default. */
    val enabledLanguages: Set<InputLanguage> = InputLanguage.entries.toSet(),
    val lastLanguage: InputLanguage = InputLanguage.NEPALI_ROMAN,
    val typing: TypingSettings = TypingSettings(),
    val translation: TranslationSettings = TranslationSettings(),
    val voice: VoiceSettings = VoiceSettings(),
    val appearance: AppearanceSettings = AppearanceSettings(),
    val feedback: FeedbackSettings = FeedbackSettings(),
    /** Global incognito: no learning, no history, no translation calls, in every field. */
    val incognito: Boolean = false,
    /** Set once the user finished the first-run setup screens. */
    val onboardingDone: Boolean = false,
) {
    /** Languages in switch order; never empty. */
    val languageCycle: List<InputLanguage>
        get() = InputLanguage.entries.filter { it in enabledLanguages }.ifEmpty { listOf(InputLanguage.ENGLISH) }
}

data class TypingSettings(
    val suggestionsEnabled: Boolean = true,
    /** "Auto-shuddha": space commits the best dictionary candidate instead of the literal conversion. */
    val autoCorrectEnabled: Boolean = true,
    val learningEnabled: Boolean = true,
    val nextWordPrediction: Boolean = true,
    val glideTypingEnabled: Boolean = true,
    val showGlideTrail: Boolean = true,
    val doubleSpacePeriod: Boolean = true,
    /** In Nepali modes "." is typed as the danda "।". */
    val nepaliPurnaBiram: Boolean = true,
    /**
     * Roman Nepali types digits as ०-९ (0-9 on a hold). Direct Devanagari always does; without
     * this switch Roman Nepali types 0-9 and gives ०-९ on a hold.
     */
    val nepaliDigits: Boolean = false,
    val autoCapitalizeEnglish: Boolean = true,
    val shortcutsEnabled: Boolean = true,
    /** While a figure of two to nine digits is typed, offer it written out in words. */
    val amountInWords: Boolean = true,
    /** After a Nepali verb, offer the same verb at the other levels of respect (गर्यौ, गर्नुभयो). */
    val respectLevels: Boolean = true,
    /** Long-press on the space bar moves the cursor instead of opening the language picker. */
    val spaceBarCursorControl: Boolean = true,
)

enum class TranslationDisplay {
    /** Show the translation above the suggestions; tap to insert it. */
    PREVIEW,

    /** Replace the typed sentence with its translation when the user taps the translate button. */
    REPLACE,
}

data class TranslationSettings(
    val enabled: Boolean = false,
    /** Typed text leaves the device only after the user has accepted the disclosure. */
    val consentGiven: Boolean = false,
    /** ISO-639-1 code of the target language. */
    val targetLanguage: String = "en",
    val display: TranslationDisplay = TranslationDisplay.PREVIEW,
    /** Translate while typing (debounced) instead of only on button press. */
    val instant: Boolean = true,
) {
    val canSendText: Boolean get() = enabled && consentGiven
}

data class VoiceSettings(
    val language: InputLanguage = InputLanguage.NEPALI_ROMAN,
    val preferOffline: Boolean = false,
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val highContrast: Boolean = false,
    /** Keyboard height multiplier, clamped to [MIN_HEIGHT_SCALE]..[MAX_HEIGHT_SCALE]. */
    val heightScale: Float = 1.0f,
    val showNumberRow: Boolean = true,
    val keyBorders: Boolean = true,
    /** Small label in the corner of a key: the symbol that holding the key types. */
    val showKeyHints: Boolean = true,
    /** Label size multiplier for readability. */
    val labelScale: Float = 1.0f,
) {
    companion object {
        const val MIN_HEIGHT_SCALE = 0.8f
        const val MAX_HEIGHT_SCALE = 1.3f
        const val MIN_LABEL_SCALE = 0.85f
        const val MAX_LABEL_SCALE = 1.3f
    }
}

enum class HapticStrength { OFF, SYSTEM, LIGHT, MEDIUM, STRONG }

data class FeedbackSettings(
    val haptic: HapticStrength = HapticStrength.SYSTEM,
    val soundOn: Boolean = false,
    /** 0.0..1.0 */
    val soundVolume: Float = 0.3f,
    val keyPopup: Boolean = true,
)

/** Persistent store of [KeyboardSettings]. Implementations must be safe to call from any thread. */
interface SettingsRepository {
    val settings: Flow<KeyboardSettings>

    suspend fun update(transform: (KeyboardSettings) -> KeyboardSettings)
}
