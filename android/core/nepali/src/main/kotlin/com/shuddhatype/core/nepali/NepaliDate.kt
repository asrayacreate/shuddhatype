package com.shuddhatype.core.nepali

/** A day in the Bikram Sambat calendar. */
data class BsDate(
    val year: Int,
    /** 1 (बैशाख) to 12 (चैत). */
    val month: Int,
    val day: Int,
    /** 0 (आइतबार) to 6 (शनिबार). */
    val weekday: Int,
)

/**
 * Dates in Bikram Sambat.
 *
 * Every letter, bill and quotation written in Nepal is dated in BS, and there is no formula for
 * it: month lengths are worked out from astronomical data for each year, and Baisakh can have
 * 30, 31 or 32 days. The only way to convert is a table. This one covers 1975 to 2099 BS and is
 * the table of the old app, unchanged; the tests pin it to published New Year dates.
 *
 * Only 13 different year shapes occur in those 125 years, so a year is stored as an index into
 * [SHAPES].
 */
object NepaliDate {

    const val FIRST_YEAR = 1975
    const val LAST_YEAR = 2099

    /**
     * @param month 1-12 and [day] 1-31, as a person writes them
     * @return null for a day before 1975 BS or after 2099 BS
     */
    fun fromGregorian(year: Int, month: Int, day: Int): BsDate? {
        var left = civilDays(year, month, day) - EPOCH_DAYS
        if (left < 0) return null
        // 13 April 1918 was a Saturday.
        val weekday = ((left + EPOCH_WEEKDAY) % 7).toInt()

        for (bsYear in FIRST_YEAR..LAST_YEAR) {
            val months = shapeOf(bsYear)
            val total = months.sum()
            if (left >= total) {
                left -= total
                continue
            }
            for (m in months.indices) {
                if (left >= months[m]) {
                    left -= months[m]
                    continue
                }
                return BsDate(bsYear, m + 1, left.toInt() + 1, weekday)
            }
        }
        return null
    }

    fun monthName(month: Int): String = MONTHS[month - 1]

    fun weekdayName(weekday: Int): String = WEEKDAYS[weekday]

    /** Days in each month of [year], Baisakh first; null outside the table. */
    fun monthLengths(year: Int): List<Int>? =
        if (year in FIRST_YEAR..LAST_YEAR) shapeOf(year).toList() else null

    /**
     * The four ways a date is written on Nepali papers. Which one is wanted cannot be guessed:
     * a ledger has २०८३/०९/०६ and a letter is headed २०८३ पुस ६.
     */
    fun formats(date: BsDate): List<String> {
        val year = digits(date.year)
        val day = digits(date.day)
        val month = monthName(date.month)
        return listOf(
            "$year/${digits(date.month, 2)}/${digits(date.day, 2)}",
            "$year $month $day",
            "$year साल $month $day गते",
            "$month $day, $year ${weekdayName(date.weekday)}",
        )
    }

    /** [n] in Devanagari digits, padded with zeros to [width]. */
    fun digits(n: Int, width: Int = 0): String = NepaliNumber.toNepaliDigits(n.toString().padStart(width, '0'))

    private fun shapeOf(year: Int): IntArray = SHAPES[MAP[year - FIRST_YEAR].digitToInt(SHAPE_RADIX)]

    /**
     * Days since 1970-01-01 for a Gregorian date. Plain arithmetic: there is no time zone to get
     * wrong and nothing that needs an Android class.
     */
    private fun civilDays(y: Int, m: Int, d: Int): Long {
        val yy = if (m <= 2) y - 1 else y
        val era = (if (yy >= 0) yy else yy - 399) / 400
        val yoe = (yy - era * 400).toLong()
        val mp = (m + 9) % 12
        val doy = (153L * mp + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era.toLong() * 146097 + doe - 719468
    }

    /** 13 April 1918, which is Baisakh 1 of 1975 BS. */
    private val EPOCH_DAYS = civilDays(1918, 4, 13)
    private const val EPOCH_WEEKDAY = 6
    private const val SHAPE_RADIX = 36

    private val MONTHS = arrayOf(
        "बैशाख", "जेठ", "असार", "साउन", "भदौ", "असोज",
        "कात्तिक", "मंसिर", "पुस", "माघ", "फागुन", "चैत",
    )

    private val WEEKDAYS = arrayOf("आइतबार", "सोमबार", "मंगलबार", "बुधबार", "बिहीबार", "शुक्रबार", "शनिबार")

    // The 13 shapes a BS year can take, as month lengths for Baisakh..Chaitra.
    private val SHAPES = arrayOf(
        intArrayOf(31, 31, 32, 32, 31, 30, 30, 29, 30, 29, 30, 30),
        intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 31),
        intArrayOf(30, 32, 31, 32, 31, 31, 29, 30, 30, 29, 29, 31),
        intArrayOf(31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30),
        intArrayOf(31, 31, 31, 32, 31, 31, 29, 30, 30, 29, 29, 31),
        intArrayOf(31, 31, 31, 32, 31, 31, 29, 30, 30, 29, 30, 30),
        intArrayOf(31, 32, 31, 32, 31, 30, 30, 29, 30, 29, 30, 30),
        intArrayOf(31, 31, 31, 32, 31, 31, 30, 29, 30, 29, 30, 30),
        intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 30),
        intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 30, 29, 31),
        intArrayOf(31, 31, 32, 31, 32, 30, 30, 29, 30, 29, 30, 30),
        intArrayOf(30, 32, 31, 32, 31, 30, 30, 30, 29, 30, 29, 31),
        intArrayOf(30, 32, 31, 32, 31, 31, 29, 30, 29, 30, 29, 31)
    )

    // One base-36 digit per year from 1975 BS, indexing into SHAPES.
    private const val MAP =
        "01230143015361738973893a1b301b3014301530153697389731b3a1b3" +
        "01230153015361738973893a1b301c3014301536173897389331b301b3" +
        "014301530"
}
