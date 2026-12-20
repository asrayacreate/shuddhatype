package com.shuddhatype.core.theme

import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

class PaletteContrastTest {

    private fun pairs(p: KeyboardPalette) = mapOf(
        "key label" to (p.keyLabel to p.keyBackground),
        "key label pressed" to (p.keyLabel to p.keyBackgroundPressed),
        "function label" to (p.functionKeyLabel to p.functionKeyBackground),
        "action label" to (p.actionKeyLabel to p.actionKeyBackground),
        "strip text" to (p.stripText to p.stripBackground),
        "strip highlight" to (p.stripHighlight to p.stripBackground),
        "popup" to (p.popupText to p.popupBackground),
    )

    private fun check(name: String, palette: KeyboardPalette, minText: Double, minHint: Double) {
        pairs(palette).forEach { (label, colours) ->
            val ratio = ContrastMath.contrastRatio(colours.first, colours.second)
            assertWithMessage("$name $label contrast").that(ratio).isAtLeast(minText)
        }
        val hint = ContrastMath.contrastRatio(palette.keyHint, palette.keyBackground)
        assertWithMessage("$name hint contrast").that(hint).isAtLeast(minHint)
    }

    @Test fun standardPalettesMeetWcagAA() {
        check("light", Palettes.LIGHT, minText = 4.5, minHint = 3.0)
        check("dark", Palettes.DARK, minText = 4.5, minHint = 3.0)
    }

    @Test fun highContrastPalettesMeetWcagAAA() {
        check("hc light", Palettes.HIGH_CONTRAST_LIGHT, minText = 7.0, minHint = 7.0)
        check("hc dark", Palettes.HIGH_CONTRAST_DARK, minText = 7.0, minHint = 7.0)
    }
}
