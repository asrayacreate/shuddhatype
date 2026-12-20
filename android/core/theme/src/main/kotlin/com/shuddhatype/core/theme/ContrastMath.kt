package com.shuddhatype.core.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** WCAG 2.x relative luminance and contrast ratio for opaque ARGB colours. */
object ContrastMath {

    fun alpha(argb: Int): Int = (argb ushr 24) and 0xFF

    fun relativeLuminance(argb: Int): Double {
        fun channel(shift: Int): Double {
            val v = ((argb shr shift) and 0xFF) / 255.0
            return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    /** Contrast ratio between 1.0 and 21.0. Both colours must be opaque. */
    fun contrastRatio(foreground: Int, background: Int): Double {
        require(alpha(foreground) == 0xFF && alpha(background) == 0xFF) { "Contrast needs opaque colours" }
        val a = relativeLuminance(foreground)
        val b = relativeLuminance(background)
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }

    /** [preferred] if it meets [minRatio] on [background], otherwise black or white, whichever is stronger. */
    fun ensureContrast(preferred: Int, background: Int, minRatio: Double): Int {
        if (contrastRatio(preferred, background) >= minRatio) return preferred
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        return if (contrastRatio(black, background) >= contrastRatio(white, background)) black else white
    }
}
