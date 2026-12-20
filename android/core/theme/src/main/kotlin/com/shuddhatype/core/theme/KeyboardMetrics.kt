package com.shuddhatype.core.theme

import com.shuddhatype.core.common.AppearanceSettings
import kotlin.math.min

/** What the keyboard knows about the screen; filled from DisplayMetrics and Configuration. */
data class DisplaySpec(
    val widthPx: Int,
    val heightPx: Int,
    /** px per dp (DisplayMetrics.density). */
    val density: Float,
    /** Configuration.fontScale. */
    val fontScale: Float = 1f,
) {
    val isLandscape: Boolean get() = widthPx > heightPx
}

/** A text style resolved to pixels. */
data class TextMetrics(
    val sizePx: Float,
    /** Vertical room one line needs, including Devanagari marks above and below. */
    val lineHeightPx: Float,
)

/** Every size the keyboard view needs, in px, for one screen and one set of settings. */
data class KeyboardMetrics(
    val rowHeightPx: Int,
    val numberRowHeightPx: Int,
    val stripHeightPx: Int,
    val keyGapPx: Int,
    val verticalPaddingPx: Int,
    val keyboardHeightPx: Int,
    val cornerRadiusPx: Float,
    val borderWidthPx: Float,
    val elevationPx: Float,
    val latinLabel: TextMetrics,
    val devanagariLabel: TextMetrics,
    val hint: TextMetrics,
    val suggestion: TextMetrics,
    val devanagariSuggestion: TextMetrics,
    /** True when the height had to be reduced to fit the screen. */
    val heightLimited: Boolean,
)

/**
 * Turns screen size, density, font scale and the user's height/label settings into pixel sizes.
 *
 * Devanagari needs more vertical room than Latin: vowel signs and the chandrabindu sit above
 * the headline (ि े ै ँ) and others hang below (ु ू ृ ्). Labels are sized so a full stack fits
 * inside the key with [DEVANAGARI_LINE_HEIGHT], instead of being clipped.
 */
object KeyboardMetricsCalculator {
    const val LATIN_LINE_HEIGHT = 1.25f
    const val DEVANAGARI_LINE_HEIGHT = 1.55f

    private const val PORTRAIT_ROW_DP = 54f
    private const val LANDSCAPE_ROW_DP = 42f
    private const val NUMBER_ROW_FACTOR = 0.8f
    private const val PORTRAIT_STRIP_DP = 44f
    private const val LANDSCAPE_STRIP_DP = 38f
    private const val VERTICAL_PADDING_DP = 6f

    /** Smallest row that still gives a usable touch target. */
    private const val MIN_ROW_DP_PORTRAIT = 40f
    private const val MIN_ROW_DP_LANDSCAPE = 32f

    /** Share of the screen height the keyboard (with suggestion strip) may take. */
    private const val MAX_SHARE_PORTRAIT = 0.45f
    private const val MAX_SHARE_LANDSCAPE = 0.6f

    private const val MAX_FONT_SCALE = 1.3f
    private const val LATIN_LABEL_SP = 22f
    private const val HINT_SP = 10f
    private const val SUGGESTION_SP = 16f
    private const val DEVANAGARI_BOOST = 1.12f

    /** Letter rows below the optional number row (QWERTY: 3 letter rows + bottom row). */
    const val MAIN_ROWS = 4

    fun calculate(display: DisplaySpec, appearance: AppearanceSettings, shape: KeyShape): KeyboardMetrics {
        val d = display.density
        val landscape = display.isLandscape
        val heightScale = appearance.heightScale.coerceIn(AppearanceSettings.MIN_HEIGHT_SCALE, AppearanceSettings.MAX_HEIGHT_SCALE)
        val labelScale = appearance.labelScale.coerceIn(AppearanceSettings.MIN_LABEL_SCALE, AppearanceSettings.MAX_LABEL_SCALE)
        val fontScale = display.fontScale.coerceIn(0.85f, MAX_FONT_SCALE)

        val minRowPx = (if (landscape) MIN_ROW_DP_LANDSCAPE else MIN_ROW_DP_PORTRAIT) * d
        var rowPx = (if (landscape) LANDSCAPE_ROW_DP else PORTRAIT_ROW_DP) * d * heightScale
        val stripPx = (if (landscape) LANDSCAPE_STRIP_DP else PORTRAIT_STRIP_DP) * d
        val paddingPx = VERTICAL_PADDING_DP * d
        val rowUnits = MAIN_ROWS + if (appearance.showNumberRow) NUMBER_ROW_FACTOR else 0f

        val maxHeight = display.heightPx * if (landscape) MAX_SHARE_LANDSCAPE else MAX_SHARE_PORTRAIT
        var limited = false
        val fixedPx = stripPx + 2 * paddingPx
        if (fixedPx + rowPx * rowUnits > maxHeight) {
            rowPx = maxOf(minRowPx, (maxHeight - fixedPx) / rowUnits)
            limited = true
        }

        // Round to whole pixels first: the view lays out with integers, and labels must fit
        // the space that is really there, not a fractional one.
        val rowInt = rowPx.toInt()
        val numberRowInt = (rowPx * NUMBER_ROW_FACTOR).toInt()
        val stripInt = stripPx.toInt()
        val paddingInt = paddingPx.toInt()
        val gapInt = (shape.gapDp * d).toInt()
        val usableKeyHeight = (rowInt - gapInt).toFloat()

        val latinSize = min(usableKeyHeight / LATIN_LINE_HEIGHT * 0.75f, LATIN_LABEL_SP * d * fontScale) * labelScale
        val latin = min(latinSize, usableKeyHeight / LATIN_LINE_HEIGHT).let { TextMetrics(it, it * LATIN_LINE_HEIGHT) }
        val devaSize = min(latin.sizePx * DEVANAGARI_BOOST, usableKeyHeight / DEVANAGARI_LINE_HEIGHT)
        val deva = TextMetrics(devaSize, devaSize * DEVANAGARI_LINE_HEIGHT)
        val hintSize = maxOf(HINT_SP * d * min(fontScale, 1.15f), latin.sizePx * 0.45f).coerceAtMost(usableKeyHeight * 0.3f)
        val hint = TextMetrics(hintSize, hintSize * LATIN_LINE_HEIGHT)

        val stripUsable = stripInt * 0.9f
        val suggestionSize = min(SUGGESTION_SP * d * fontScale, stripUsable / LATIN_LINE_HEIGHT)
        val suggestion = TextMetrics(suggestionSize, suggestionSize * LATIN_LINE_HEIGHT)
        val devaSuggestionSize = min(suggestionSize * DEVANAGARI_BOOST, stripUsable / DEVANAGARI_LINE_HEIGHT)
        val devaSuggestion = TextMetrics(devaSuggestionSize, devaSuggestionSize * DEVANAGARI_LINE_HEIGHT)

        val totalInt = stripInt + 2 * paddingInt + rowInt * MAIN_ROWS + if (appearance.showNumberRow) numberRowInt else 0

        return KeyboardMetrics(
            rowHeightPx = rowInt,
            numberRowHeightPx = numberRowInt,
            stripHeightPx = stripInt,
            keyGapPx = gapInt,
            verticalPaddingPx = paddingInt,
            keyboardHeightPx = totalInt,
            cornerRadiusPx = shape.cornerRadiusDp * d,
            borderWidthPx = shape.borderWidthDp * d,
            elevationPx = shape.elevationDp * d,
            latinLabel = latin,
            devanagariLabel = deva,
            hint = hint,
            suggestion = suggestion,
            devanagariSuggestion = devaSuggestion,
            heightLimited = limited,
        )
    }
}
