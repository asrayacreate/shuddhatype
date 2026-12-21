package com.shuddhatype.core.nepali

/**
 * Amounts in English words, grouped the Nepali way.
 *
 * Half the paperwork in a Nepali office is in English (invoices, cheques, contracts), and a
 * Nepali invoice written in English still says "Five Lakh Forty Five Thousand": that is the
 * number everyone in the room is holding in their head. "Five Hundred Forty Five Thousand"
 * would be correct English and the wrong document.
 */
object EnglishNumber {

    /**
     * @param digits plain Latin digits
     * @return the number in words, or null when [NepaliNumber] would not spell it out either
     */
    fun toWords(digits: String): String? {
        if (!NepaliNumber.isAmount(digits)) return null
        val n = digits.toLong()
        if (n == 0L) return "Zero"

        val words = StringBuilder()
        var rest = n
        for ((value, name) in SCALES) {
            val count = (rest / value).toInt()
            if (count > 0) {
                words.append(underThousand(count)).append(' ').append(name).append(' ')
                rest %= value
            }
        }
        if (rest > 0) words.append(underThousand(rest.toInt()))
        return words.toString().trim()
    }

    /** 1-999, the largest block that sits under any scale word. */
    private fun underThousand(n: Int): String {
        val words = StringBuilder()
        val hundreds = n / 100
        val rest = n % 100
        if (hundreds > 0) {
            words.append(UNITS[hundreds]).append(" Hundred")
            if (rest > 0) words.append(' ')
        }
        if (rest in 1..19) {
            words.append(UNITS[rest])
        } else if (rest >= 20) {
            words.append(TENS[rest / 10])
            if (rest % 10 > 0) words.append(' ').append(UNITS[rest % 10])
        }
        return words.toString()
    }

    private val SCALES = listOf(
        10_000_000L to "Crore",
        100_000L to "Lakh",
        1_000L to "Thousand",
    )

    private val UNITS = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
        "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen",
    )

    private val TENS = arrayOf("", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety")
}
