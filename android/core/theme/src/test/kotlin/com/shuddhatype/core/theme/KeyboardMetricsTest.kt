package com.shuddhatype.core.theme

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.common.AppearanceSettings
import org.junit.Test

class KeyboardMetricsTest {
    /** A common 1080x2400 phone at 420 dpi (density 2.625). */
    private val phone = DisplaySpec(widthPx = 1080, heightPx = 2400, density = 2.625f)
    private val landscape = DisplaySpec(widthPx = 2400, heightPx = 1080, density = 2.625f)
    private val shape = ShapeTokens.STANDARD

    private fun calc(display: DisplaySpec = phone, appearance: AppearanceSettings = AppearanceSettings()) =
        KeyboardMetricsCalculator.calculate(display, appearance, shape)

    @Test fun portraitDefaults() {
        val m = calc()
        assertThat(m.rowHeightPx).isEqualTo((54 * 2.625f).toInt())
        assertThat(m.heightLimited).isFalse()
        assertThat(m.keyboardHeightPx.toFloat()).isAtMost(2400 * 0.45f)
        assertThat(m.cornerRadiusPx).isWithin(1e-3f).of(8 * 2.625f)
    }

    @Test fun heightScaleIsClampedToAllowedRange() {
        val tall = calc(appearance = AppearanceSettings(heightScale = 5f))
        val max = calc(appearance = AppearanceSettings(heightScale = AppearanceSettings.MAX_HEIGHT_SCALE))
        assertThat(tall.rowHeightPx).isEqualTo(max.rowHeightPx)
        val short = calc(appearance = AppearanceSettings(heightScale = 0.1f))
        assertThat(short.rowHeightPx).isEqualTo(calc(appearance = AppearanceSettings(heightScale = AppearanceSettings.MIN_HEIGHT_SCALE)).rowHeightPx)
    }

    @Test fun numberRowAddsHeight() {
        val without = calc(appearance = AppearanceSettings(showNumberRow = false))
        val with = calc(appearance = AppearanceSettings(showNumberRow = true))
        assertThat(with.keyboardHeightPx - without.keyboardHeightPx).isEqualTo(with.numberRowHeightPx)
    }

    @Test fun landscapeIsLimitedToScreenShareButKeepsTouchTargets() {
        val m = calc(display = landscape, appearance = AppearanceSettings(heightScale = 1.3f, showNumberRow = true))
        assertThat(m.keyboardHeightPx.toFloat()).isAtMost(1080 * 0.6f + 1)
        assertThat(m.rowHeightPx.toFloat()).isAtLeast(32 * 2.625f - 1)
    }

    @Test fun devanagariLabelFitsWithMarksAboveAndBelow() {
        for (scale in listOf(0.85f, 1f, 1.3f)) {
            for (display in listOf(phone, landscape, phone.copy(fontScale = 2f))) {
                val m = calc(display = display, appearance = AppearanceSettings(labelScale = scale))
                val usable = m.rowHeightPx - m.keyGapPx
                assertThat(m.devanagariLabel.lineHeightPx).isAtMost(usable + 0.5f)
                assertThat(m.devanagariLabel.lineHeightPx / m.devanagariLabel.sizePx).isWithin(1e-3f).of(KeyboardMetricsCalculator.DEVANAGARI_LINE_HEIGHT)
                assertThat(m.devanagariSuggestion.lineHeightPx).isAtMost(m.stripHeightPx.toFloat())
            }
        }
    }

    @Test fun devanagariLabelsAreAtLeastAsLargeAsLatinWhenRoomAllows() {
        val m = calc()
        assertThat(m.devanagariLabel.sizePx).isAtLeast(m.latinLabel.sizePx)
    }

    @Test fun hugeFontScaleIsCapped() {
        val normal = calc()
        val huge = calc(display = phone.copy(fontScale = 2f))
        assertThat(huge.suggestion.sizePx).isAtMost(normal.suggestion.sizePx * 1.3f + 0.01f)
    }
}
