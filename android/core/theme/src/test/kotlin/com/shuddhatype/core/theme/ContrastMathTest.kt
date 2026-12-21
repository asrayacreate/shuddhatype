package com.shuddhatype.core.theme

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class ContrastMathTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    @Test fun knownRatios() {
        assertThat(ContrastMath.contrastRatio(black, white)).isWithin(1e-9).of(21.0)
        assertThat(ContrastMath.contrastRatio(white, white)).isWithin(1e-9).of(1.0)
        // #777777 on white is the classic 4.48:1 that just fails AA.
        assertThat(ContrastMath.contrastRatio(0xFF777777.toInt(), white)).isWithin(0.01).of(4.48)
    }

    @Test fun ensureContrastFallsBackToBlackOrWhite() {
        val lightGrey = 0xFFDDDDDD.toInt()
        assertThat(ContrastMath.ensureContrast(lightGrey, white, 4.5)).isEqualTo(black)
        assertThat(ContrastMath.ensureContrast(0xFF333333.toInt(), black, 4.5)).isEqualTo(white)
        assertThat(ContrastMath.ensureContrast(black, white, 4.5)).isEqualTo(black)
    }

    @Test fun translucentColoursAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { ContrastMath.contrastRatio(0x80000000.toInt(), white) }
    }
}
