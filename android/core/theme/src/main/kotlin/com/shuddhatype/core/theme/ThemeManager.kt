package com.shuddhatype.core.theme

import com.shuddhatype.core.common.AppearanceSettings
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Everything the keyboard draws with, resolved from settings and the system dark mode. */
data class KeyboardTheme(
    val palette: KeyboardPalette,
    val shape: KeyShape,
    val isDark: Boolean,
    val highContrast: Boolean,
)

object ThemeResolver {
    fun resolve(appearance: AppearanceSettings, systemDark: Boolean): KeyboardTheme {
        val dark = when (appearance.themeMode) {
            ThemeMode.SYSTEM -> systemDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        val palette = when {
            appearance.highContrast && dark -> Palettes.HIGH_CONTRAST_DARK
            appearance.highContrast -> Palettes.HIGH_CONTRAST_LIGHT
            dark -> Palettes.DARK
            else -> Palettes.LIGHT
        }
        val baseShape = when {
            appearance.highContrast -> ShapeTokens.HIGH_CONTRAST
            dark -> ShapeTokens.FLAT
            else -> ShapeTokens.STANDARD
        }
        // High contrast always keeps borders: they are how keys are told apart there.
        val shape = if (appearance.keyBorders || appearance.highContrast) baseShape else baseShape.copy(borderWidthDp = 0f)
        return KeyboardTheme(palette, shape, dark, appearance.highContrast)
    }

    /** Night bit of Configuration.uiMode (UI_MODE_NIGHT_MASK = 0x30, UI_MODE_NIGHT_YES = 0x20). */
    fun isNightMode(uiMode: Int): Boolean = (uiMode and 0x30) == 0x20
}

/**
 * Publishes the current [KeyboardTheme]. The IME feeds system dark-mode changes from
 * onConfigurationChanged; settings come from the settings repository. Collect [theme] on the
 * main thread and redraw; values are cheap immutable objects.
 */
class ThemeManager(
    settings: Flow<KeyboardSettings>,
    scope: CoroutineScope,
    initialSystemDark: Boolean = false,
) {
    private val systemDark = MutableStateFlow(initialSystemDark)

    val theme: StateFlow<KeyboardTheme> = combine(
        settings.map { it.appearance }.distinctUntilChanged(),
        systemDark,
    ) { appearance, dark -> ThemeResolver.resolve(appearance, dark) }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, ThemeResolver.resolve(AppearanceSettings(), initialSystemDark))

    fun onUiModeChanged(uiMode: Int) {
        systemDark.value = ThemeResolver.isNightMode(uiMode)
    }
}
