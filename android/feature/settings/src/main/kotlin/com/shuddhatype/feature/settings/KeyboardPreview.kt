package com.shuddhatype.feature.settings

import android.view.View
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.viewinterop.AndroidView
import com.shuddhatype.core.common.AppearanceSettings
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.ime.layout.LayoutRequest
import com.shuddhatype.core.ime.layout.Layouts
import com.shuddhatype.core.ime.layout.ShiftState
import com.shuddhatype.core.ime.view.KeyboardView
import com.shuddhatype.core.theme.DisplaySpec
import com.shuddhatype.core.theme.KeyboardMetricsCalculator
import com.shuddhatype.core.theme.ThemeResolver

/**
 * The real keyboard view, drawn with the real theme and sizes, as a picture: it does not react
 * to touch and is hidden from screen readers. What the user sees here is what they will type on.
 */
@Composable
internal fun KeyboardPreview(appearance: AppearanceSettings, language: InputLanguage, modifier: Modifier = Modifier) {
    val systemDark = isSystemInDarkTheme()
    val layout = remember(language, appearance.showNumberRow, appearance.showKeyHints) {
        Layouts.build(
            LayoutRequest(
                language = language,
                numberRow = appearance.showNumberRow,
                devanagariHints = appearance.showKeyHints,
            ),
        )
    }
    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { },
        factory = { context ->
            KeyboardView(context).apply {
                interactive = false
                previewEnabled = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
        },
        update = { view ->
            val theme = ThemeResolver.resolve(appearance, systemDark)
            val display = view.resources.displayMetrics
            val spec = DisplaySpec(display.widthPixels, display.heightPixels, display.density, view.resources.configuration.fontScale)
            val hasSmallRow = layout.rows.any { it.heightFactor < 1f }
            val metrics = KeyboardMetricsCalculator.calculate(spec, appearance.copy(showNumberRow = hasSmallRow), theme.shape)
            view.showHints = appearance.showKeyHints
            view.setBackgroundColor(theme.palette.background)
            view.setLook(theme, metrics)
            view.setKeys(layout, ShiftState.OFF)
        },
    )
}
