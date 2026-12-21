package com.shuddhatype.core.common

/**
 * Typing modes offered by the keyboard. The order is the order in which the mode key steps
 * through them: Roman Nepali, English, direct Devanagari.
 */
enum class InputLanguage(
    /** BCP-47 tag used for voice input, spell services and subtype matching. */
    val languageTag: String,
    /** True when the keys produce Latin letters (QWERTY), even if the committed text is Devanagari. */
    val latinKeys: Boolean,
    /** What the mode key shows while this mode is in use. */
    val shortLabel: String,
) {
    /** QWERTY keys, typed Roman Nepali is converted to Devanagari ("namaste" -> "नमस्ते"). */
    NEPALI_ROMAN("ne-NP", latinKeys = true, shortLabel = "\uD83C\uDDF3\uD83C\uDDF5"),

    /** Plain English QWERTY. */
    ENGLISH("en-US", latinKeys = true, shortLabel = "EN"),

    /** Devanagari keys, characters are committed as typed. */
    NEPALI_DEVANAGARI("ne-NP", latinKeys = false, shortLabel = "दे"),
    ;

    val isNepali: Boolean get() = this != ENGLISH

    companion object {
        fun fromName(name: String?): InputLanguage? = entries.firstOrNull { it.name == name }
    }
}
