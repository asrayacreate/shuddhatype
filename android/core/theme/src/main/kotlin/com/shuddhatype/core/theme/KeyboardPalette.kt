package com.shuddhatype.core.theme

/**
 * Colour tokens of the keyboard, as ARGB ints (ready for Paint.setColor). Every text/background
 * pair is checked for WCAG contrast in the unit tests: 4.5:1 for the standard palettes and 7:1
 * for the high-contrast ones.
 */
data class KeyboardPalette(
    val background: Int,
    val keyBackground: Int,
    val keyBackgroundPressed: Int,
    /** Shift, backspace, symbols, language keys. */
    val functionKeyBackground: Int,
    /** Enter / action key. */
    val actionKeyBackground: Int,
    val keyLabel: Int,
    /** Small secondary label (long-press hint, Devanagari hint on QWERTY keys). */
    val keyHint: Int,
    val functionKeyLabel: Int,
    val actionKeyLabel: Int,
    val keyBorder: Int,
    val keyShadow: Int,
    val stripBackground: Int,
    val stripText: Int,
    /** The suggestion that space will commit, and active toolbar icons. */
    val stripHighlight: Int,
    val divider: Int,
    val gestureTrail: Int,
    val popupBackground: Int,
    val popupText: Int,
)

/** Built-in palettes. Brand colours follow the Nepali flag: crimson and blue. */
object Palettes {
    private fun c(argb: Long): Int = argb.toInt()

    val LIGHT = KeyboardPalette(
        background = c(0xFFE9E5DF),
        keyBackground = c(0xFFFFFFFF),
        keyBackgroundPressed = c(0xFFD6D1CA),
        functionKeyBackground = c(0xFFCFCAC3),
        actionKeyBackground = c(0xFFC8232B),
        keyLabel = c(0xFF1C1B1A),
        keyHint = c(0xFF6B655F),
        functionKeyLabel = c(0xFF1C1B1A),
        actionKeyLabel = c(0xFFFFFFFF),
        keyBorder = c(0x1F000000),
        keyShadow = c(0x33000000),
        stripBackground = c(0xFFE9E5DF),
        stripText = c(0xFF1C1B1A),
        stripHighlight = c(0xFF003893),
        divider = c(0xFFD3CEC7),
        gestureTrail = c(0xCCC8232B),
        popupBackground = c(0xFFFFFFFF),
        popupText = c(0xFF1C1B1A),
    )

    val DARK = KeyboardPalette(
        background = c(0xFF121212),
        keyBackground = c(0xFF2B2B2E),
        keyBackgroundPressed = c(0xFF3E3E42),
        functionKeyBackground = c(0xFF1E1E21),
        actionKeyBackground = c(0xFFC8232B),
        keyLabel = c(0xFFF2EFEA),
        keyHint = c(0xFFA7A29C),
        functionKeyLabel = c(0xFFF2EFEA),
        actionKeyLabel = c(0xFFFFFFFF),
        keyBorder = c(0x29FFFFFF),
        keyShadow = c(0x00000000),
        stripBackground = c(0xFF121212),
        stripText = c(0xFFF2EFEA),
        stripHighlight = c(0xFF8FB4FF),
        divider = c(0xFF2E2E31),
        gestureTrail = c(0xCCFF6B6B),
        popupBackground = c(0xFF3E3E42),
        popupText = c(0xFFF2EFEA),
    )

    val HIGH_CONTRAST_LIGHT = KeyboardPalette(
        background = c(0xFFFFFFFF),
        keyBackground = c(0xFFFFFFFF),
        keyBackgroundPressed = c(0xFFBDBDBD),
        functionKeyBackground = c(0xFFE0E0E0),
        actionKeyBackground = c(0xFF000000),
        keyLabel = c(0xFF000000),
        keyHint = c(0xFF333333),
        functionKeyLabel = c(0xFF000000),
        actionKeyLabel = c(0xFFFFFFFF),
        keyBorder = c(0xFF000000),
        keyShadow = c(0x00000000),
        stripBackground = c(0xFFFFFFFF),
        stripText = c(0xFF000000),
        stripHighlight = c(0xFF002266),
        divider = c(0xFF000000),
        gestureTrail = c(0xFF002266),
        popupBackground = c(0xFF000000),
        popupText = c(0xFFFFFFFF),
    )

    val HIGH_CONTRAST_DARK = KeyboardPalette(
        background = c(0xFF000000),
        keyBackground = c(0xFF000000),
        keyBackgroundPressed = c(0xFF444444),
        functionKeyBackground = c(0xFF1A1A1A),
        actionKeyBackground = c(0xFFFFD400),
        keyLabel = c(0xFFFFFFFF),
        keyHint = c(0xFFDDDDDD),
        functionKeyLabel = c(0xFFFFFFFF),
        actionKeyLabel = c(0xFF000000),
        keyBorder = c(0xFFFFFFFF),
        keyShadow = c(0x00000000),
        stripBackground = c(0xFF000000),
        stripText = c(0xFFFFFFFF),
        stripHighlight = c(0xFFFFD400),
        divider = c(0xFFFFFFFF),
        gestureTrail = c(0xFFFFD400),
        popupBackground = c(0xFFFFFFFF),
        popupText = c(0xFF000000),
    )
}
