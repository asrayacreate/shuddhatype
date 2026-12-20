package com.shuddhatype.core.translation

/**
 * Bundled everyday phrases, so the most common greetings translate with no network at all.
 * Lookups ignore case, surrounding spaces and final punctuation.
 */
class OfflinePhrasebook(pairs: List<Pair<String, String>>) {
    private val neToEn = HashMap<String, String>()
    private val enToNe = HashMap<String, String>()

    init {
        for ((ne, en) in pairs) {
            neToEn.putIfAbsent(normalize(ne), en)
            enToNe.putIfAbsent(normalize(en), ne)
        }
    }

    fun lookup(source: String, target: String, text: String): String? = when (source to target) {
        "ne" to "en" -> neToEn[normalize(text)]
        "en" to "ne" -> enToNe[normalize(text)]
        else -> null
    }

    private fun normalize(text: String): String =
        text.trim().trimEnd('।', '?', '!', '.', ',', ' ').lowercase()

    companion object {
        fun default(): OfflinePhrasebook = OfflinePhrasebook(
            listOf(
                "नमस्ते" to "Hello",
                "नमस्कार" to "Greetings",
                "धन्यवाद" to "Thank you",
                "तपाईंलाई कस्तो छ" to "How are you",
                "तिमीलाई कस्तो छ" to "How are you",
                "म ठिक छु" to "I am fine",
                "हो" to "Yes",
                "होइन" to "No",
                "माफ गर्नुहोस्" to "Sorry",
                "कृपया" to "Please",
                "ठिक छ" to "Okay",
                "शुभ प्रभात" to "Good morning",
                "शुभ रात्री" to "Good night",
                "फेरि भेटौँला" to "See you again",
                "स्वागत छ" to "Welcome",
                "मलाई थाहा छैन" to "I don't know",
                "बधाई छ" to "Congratulations",
                "जन्मदिनको शुभकामना" to "Happy birthday",
                "तपाईंको नाम के हो" to "What is your name",
                "मेरो नाम" to "My name is",
            ),
        )
    }
}
