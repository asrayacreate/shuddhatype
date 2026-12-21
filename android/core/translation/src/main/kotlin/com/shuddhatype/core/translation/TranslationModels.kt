package com.shuddhatype.core.translation

/** What the text being translated is written in. */
enum class SourceLanguage {
    /** Devanagari means Nepali, Latin letters mean English. */
    AUTO,
    NEPALI,

    /** Nepali in Latin letters: converted to Devanagari before translating. */
    ROMAN_NEPALI,
    ENGLISH,
}

data class TranslationRequest(
    val text: String,
    val source: SourceLanguage,
    /** ISO-639-1 code of the target language, e.g. "en". */
    val targetLanguage: String,
)

enum class TranslationOrigin { MEMORY_CACHE, DISK_CACHE, PHRASEBOOK, NETWORK }

enum class UnavailableReason {
    EMPTY,
    TOO_LONG,

    /** The text contains something that must not leave the device (OTP, e-mail, link, number). */
    SENSITIVE,
    SAME_LANGUAGE,

    /** No translation service is configured in this build. */
    NOT_CONFIGURED,
    OFFLINE,

    /** Recent requests failed; waiting before trying the network again. */
    TEMPORARILY_UNAVAILABLE,
    RATE_LIMITED,
    TIMEOUT,
    FAILED,
}

sealed interface TranslationOutcome {
    data class Success(
        val text: String,
        /** Resolved ISO code of the source text. */
        val sourceLanguage: String,
        val origin: TranslationOrigin,
    ) : TranslationOutcome

    data class Unavailable(val reason: UnavailableReason) : TranslationOutcome
}

/** Target languages offered in settings: ISO code to the name shown to the user. */
object TranslationLanguages {
    val targets: List<Pair<String, String>> = listOf(
        "en" to "English",
        "ne" to "नेपाली",
        "hi" to "हिन्दी",
        "zh" to "中文",
        "ja" to "日本語",
        "ko" to "한국어",
        "ar" to "العربية",
        "fr" to "Français",
        "de" to "Deutsch",
        "es" to "Español",
    )
}
