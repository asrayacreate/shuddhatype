package com.shuddhatype.core.common

/** Typing modes offered by the keyboard. The order is the order of the language-switch cycle. */
enum class InputLanguage(
    /** BCP-47 tag used for voice input, spell services and subtype matching. */
    val languageTag: String,
    /** True when the keys produce Latin letters (QWERTY), even if the committed text is Devanagari. */
    val latinKeys: Boolean,
    /** Short label for the language key. */
    val shortLabel: String,
) {
    /** QWERTY keys, typed Roman Nepali is converted to Devanagari ("namaste" -> "नमस्ते"). */
    NEPALI_ROMAN("ne-NP", latinKeys = true, shortLabel = "ने"),

    /** Devanagari keys, characters are committed as typed. */
    NEPALI_DEVANAGARI("ne-NP", latinKeys = false, shortLabel = "क"),

    /** Plain English QWERTY. */
    ENGLISH("en-US", latinKeys = true, shortLabel = "EN"),
    ;

    val isNepali: Boolean get() = this != ENGLISH

    companion object {
        fun fromName(name: String?): InputLanguage? = entries.firstOrNull { it.name == name }
    }
}
