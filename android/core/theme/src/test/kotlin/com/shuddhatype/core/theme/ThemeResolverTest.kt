package com.shuddhatype.core.theme

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.common.AppearanceSettings
import com.shuddhatype.core.common.HapticStrength
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ThemeResolverTest {

    @Test fun systemModeFollowsNightFlag() {
        assertThat(ThemeResolver.resolve(AppearanceSettings(), systemDark = false).palette).isEqualTo(Palettes.LIGHT)
        assertThat(ThemeResolver.resolve(AppearanceSettings(), systemDark = true).palette).isEqualTo(Palettes.DARK)
    }

    @Test fun explicitModeIgnoresSystem() {
        assertThat(ThemeResolver.resolve(AppearanceSettings(themeMode = ThemeMode.LIGHT), systemDark = true).isDark).isFalse()
        assertThat(ThemeResolver.resolve(AppearanceSettings(themeMode = ThemeMode.DARK), systemDark = false).isDark).isTrue()
    }

    @Test fun highContrastKeepsBordersEvenWhenOff() {
        val theme = ThemeResolver.resolve(AppearanceSettings(highContrast = true, keyBorders = false), systemDark = true)
        assertThat(theme.palette).isEqualTo(Palettes.HIGH_CONTRAST_DARK)
        assertThat(theme.shape.borderWidthDp).isGreaterThan(1f)
    }

    @Test fun bordersCanBeTurnedOff() {
        val theme = ThemeResolver.resolve(AppearanceSettings(keyBorders = false), systemDark = false)
        assertThat(theme.shape.borderWidthDp).isEqualTo(0f)
        assertThat(theme.shape.elevationDp).isGreaterThan(0f)
    }

    @Test fun nightModeBits() {
        assertThat(ThemeResolver.isNightMode(0x21)).isTrue()
        assertThat(ThemeResolver.isNightMode(0x11)).isFalse()
    }

    @Test fun hapticTokens() {
        assertThat(HapticTokens.forStrength(HapticStrength.OFF)).isNull()
        assertThat(HapticTokens.forStrength(HapticStrength.SYSTEM)!!.useSystemConstant).isTrue()
        val light = HapticTokens.forStrength(HapticStrength.LIGHT)!!
        val strong = HapticTokens.forStrength(HapticStrength.STRONG)!!
        assertThat(strong.amplitude).isGreaterThan(light.amplitude)
        assertThat(strong.amplitude).isAtMost(255)
        assertThat(light.amplitude).isAtLeast(1)
    }

    @Test fun managerReactsToSettingsAndUiMode() = runTest {
        val settings = MutableStateFlow(KeyboardSettings())
        val manager = ThemeManager(settings, backgroundScope)
        runCurrent()
        assertThat(manager.theme.value.isDark).isFalse()

        manager.onUiModeChanged(0x20)
        runCurrent()
        assertThat(manager.theme.value.isDark).isTrue()

        settings.value = KeyboardSettings(appearance = AppearanceSettings(themeMode = ThemeMode.LIGHT, highContrast = true))
        runCurrent()
        assertThat(manager.theme.value.palette).isEqualTo(Palettes.HIGH_CONTRAST_LIGHT)
    }
}
