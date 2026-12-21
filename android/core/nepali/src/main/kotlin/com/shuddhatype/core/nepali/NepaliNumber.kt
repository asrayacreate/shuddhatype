package com.shuddhatype.core.nepali

/**
 * Amounts in Nepali words, and Nepali digit grouping.
 *
 * Every quotation, bill and cheque carries the figure twice: "रु. ५,४५,०००" and then
 * "अक्षरेपी पाँच लाख पैँतालिस हजार रुपैयाँ मात्र". The second one is written out by hand, slowly,
 * every time. Two things make this more than a lookup:
 *
 *  1. Nepali has its own word for every number from 1 to 99; none is built from parts by rule.
 *  2. The grouping is 2-2-3 (लाख, हजार, सय), so both the words and the commas break in places
 *     a general formatter gets wrong.
 */
object NepaliNumber {

    /** Anything longer is a phone or account number, not an amount. */
    const val MAX_DIGITS = 9

    /**
     * @param digits plain Latin digits
     * @return the number in words, or null when it is not an amount worth spelling out: empty,
     *   too long, or padded with a leading zero like an account number
     */
    fun toWords(digits: String): String? {
        if (!isAmount(digits)) return null
        val n = digits.toLong()
        if (n == 0L) return UNITS[0]

        val words = StringBuilder()
        var rest = n
        for ((value, name) in SCALES) {
            val count = (rest / value).toInt()
            if (count > 0) {
                words.append(UNITS[count]).append(' ').append(name).append(' ')
                rest %= value
            }
        }
        if (rest > 0) words.append(UNITS[rest.toInt()])
        return words.toString().trim()
    }

    /**
     * Devanagari digits with Nepali grouping: 545000 becomes ५,४५,०००. The first comma falls
     * after three digits, every one before that after two.
     */
    fun format(digits: String): String? {
        if (!isAmount(digits)) return null
        val grouped = StringBuilder(digits.takeLast(3))
        var head = digits.dropLast(3)
        while (head.isNotEmpty()) {
            grouped.insert(0, head.takeLast(2) + ",")
            head = head.dropLast(2)
        }
        return toNepaliDigits(grouped)
    }

    /** 0-9 written as ०-९; every other character is kept. */
    fun toNepaliDigits(text: CharSequence): String = buildString(text.length) {
        text.forEach { append(if (it in '0'..'9') NEPALI_ZERO + (it - '0') else it) }
    }

    /** The Latin digit for 0-9 or ०-९, or null for anything else. */
    fun latinDigit(c: Char): Char? = when (c) {
        in '0'..'9' -> c
        in NEPALI_ZERO..NEPALI_NINE -> '0' + (c - NEPALI_ZERO)
        else -> null
    }

    internal fun isAmount(digits: String): Boolean =
        digits.isNotEmpty() && digits.length <= MAX_DIGITS && digits.all { it in '0'..'9' } &&
            (digits.length == 1 || digits[0] != '0')

    internal const val NEPALI_ZERO = '\u0966'
    private const val NEPALI_NINE = '\u096F'

    /** Largest first, so the number is peeled apart from the top. Nine digits reach the crores. */
    private val SCALES = listOf(
        10_000_000L to "करोड",
        100_000L to "लाख",
        1_000L to "हजार",
        100L to "सय",
    )

    // 0-99 in full: the table is the algorithm.
    private val UNITS = arrayOf(
        "शून्य", "एक", "दुई", "तीन", "चार", "पाँच", "छ", "सात", "आठ", "नौ",
        "दश", "एघार", "बाह्र", "तेह्र", "चौध", "पन्ध्र", "सोह्र", "सत्र", "अठार", "उन्नाइस",
        "बीस", "एक्काइस", "बाइस", "तेइस", "चौबिस", "पच्चिस", "छब्बिस", "सत्ताइस", "अठ्ठाइस", "उनन्तिस",
        "तीस", "एकतिस", "बत्तिस", "तेत्तिस", "चौँतिस", "पैँतिस", "छत्तिस", "सैँतिस", "अठतिस", "उनन्चालिस",
        "चालिस", "एकचालिस", "बयालिस", "त्रिचालिस", "चवालिस", "पैँतालिस", "छयालिस", "सतचालिस", "अठचालिस", "उनन्चास",
        "पचास", "एकाउन्न", "बाउन्न", "त्रिपन्न", "चवन्न", "पचपन्न", "छपन्न", "सन्ताउन्न", "अन्ठाउन्न", "उनन्साठी",
        "साठी", "एकसट्ठी", "बयसट्ठी", "त्रिसट्ठी", "चौंसट्ठी", "पैंसट्ठी", "छयसट्ठी", "सतसट्ठी", "अठसट्ठी", "उनन्सत्तरी",
        "सत्तरी", "एकहत्तर", "बहत्तर", "त्रिहत्तर", "चौहत्तर", "पचहत्तर", "छयहत्तर", "सतहत्तर", "अठहत्तर", "उनासी",
        "असी", "एकासी", "बयासी", "त्रियासी", "चौरासी", "पचासी", "छयासी", "सतासी", "अठासी", "उनान्नब्बे",
        "नब्बे", "एकानब्बे", "बयानब्बे", "त्रियानब्बे", "चौरानब्बे", "पन्चानब्बे", "छयानब्बे", "सन्तानब्बे", "अन्ठानब्बे", "उनान्सय"
    )

}
