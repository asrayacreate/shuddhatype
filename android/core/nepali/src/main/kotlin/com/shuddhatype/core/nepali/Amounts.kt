package com.shuddhatype.core.nepali

/** One way of writing out a figure. */
enum class AmountForm {
    /** एक लाख तेइस हजार चार सय छपन्न */
    NEPALI_WORDS,

    /** … रुपैयाँ मात्र, as it stands on a cheque or a bill */
    NEPALI_RUPEES,

    /** १,२३,४५६: the same figure in Devanagari digits with Nepali commas */
    NEPALI_FIGURE,

    /** One Lakh Twenty Three Thousand Four Hundred Fifty Six */
    ENGLISH_WORDS,

    /** Rupees … Only */
    ENGLISH_RUPEES,
}

data class AmountChoice(val form: AmountForm, val text: String)

/** What the keyboard offers while a figure is being typed. */
object Amounts {

    /** A single digit needs no help. */
    const val MIN_DIGITS = 2

    /**
     * The figure written out five ways, Nepali first. Empty when [digits] is not an amount: one
     * digit, more than [NepaliNumber.MAX_DIGITS], or zero-padded like an account number.
     *
     * @param digits plain Latin digits
     */
    fun choices(digits: String): List<AmountChoice> {
        if (digits.length < MIN_DIGITS) return emptyList()
        val nepali = NepaliNumber.toWords(digits) ?: return emptyList()
        val figure = NepaliNumber.format(digits) ?: return emptyList()
        val english = EnglishNumber.toWords(digits) ?: return emptyList()
        return listOf(
            AmountChoice(AmountForm.NEPALI_WORDS, nepali),
            AmountChoice(AmountForm.NEPALI_RUPEES, "$nepali रुपैयाँ मात्र"),
            AmountChoice(AmountForm.NEPALI_FIGURE, figure),
            AmountChoice(AmountForm.ENGLISH_WORDS, english),
            AmountChoice(AmountForm.ENGLISH_RUPEES, "Rupees $english Only"),
        )
    }

    /**
     * The Latin digits of a figure as it was typed: digits of either script, with the spaces
     * people put between the groups ("5 45 000") left out. Null when [typed] holds anything else.
     */
    fun digitsOf(typed: CharSequence): String? {
        val digits = StringBuilder(typed.length)
        for (c in typed) {
            if (c == ' ') continue
            digits.append(NepaliNumber.latinDigit(c) ?: return null)
        }
        return digits.toString()
    }
}
