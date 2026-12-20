package com.shuddhatype.core.theme

import com.shuddhatype.core.common.HapticStrength

/** Key shape tokens in dp; converted to px by [KeyboardMetrics]. */
data class KeyShape(
    val cornerRadiusDp: Float,
    val borderWidthDp: Float,
    /** Drop-shadow offset under keys; 0 draws flat keys. */
    val elevationDp: Float,
    /** Horizontal and vertical gap between keys. */
    val gapDp: Float,
)

object ShapeTokens {
    val STANDARD = KeyShape(cornerRadiusDp = 8f, borderWidthDp = 0.5f, elevationDp = 1f, gapDp = 5f)
    val FLAT = STANDARD.copy(borderWidthDp = 0.5f, elevationDp = 0f)
    val HIGH_CONTRAST = KeyShape(cornerRadiusDp = 6f, borderWidthDp = 1.5f, elevationDp = 0f, gapDp = 5f)
}

/**
 * One key-press vibration. [useSystemConstant] means View.performHapticFeedback(KEYBOARD_TAP),
 * which follows the user's system touch-feedback setting; otherwise a one-shot vibration of
 * [durationMillis] at [amplitude] (1..255).
 */
data class HapticSpec(
    val useSystemConstant: Boolean,
    val durationMillis: Long,
    val amplitude: Int,
)

object HapticTokens {
    private val SYSTEM = HapticSpec(useSystemConstant = true, durationMillis = 0, amplitude = 0)
    private val LIGHT = HapticSpec(useSystemConstant = false, durationMillis = 8, amplitude = 60)
    private val MEDIUM = HapticSpec(useSystemConstant = false, durationMillis = 12, amplitude = 120)
    private val STRONG = HapticSpec(useSystemConstant = false, durationMillis = 18, amplitude = 200)

    /** Null means no vibration at all. */
    fun forStrength(strength: HapticStrength): HapticSpec? = when (strength) {
        HapticStrength.OFF -> null
        HapticStrength.SYSTEM -> SYSTEM
        HapticStrength.LIGHT -> LIGHT
        HapticStrength.MEDIUM -> MEDIUM
        HapticStrength.STRONG -> STRONG
    }
}
