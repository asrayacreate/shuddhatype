package com.shuddhatype.core.ime.view

import android.content.Context
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.shuddhatype.core.common.AppearanceSettings
import com.shuddhatype.core.ime.input.KeyboardViewState
import com.shuddhatype.core.ime.layout.KeyFrame
import com.shuddhatype.core.ime.layout.KeyFrames
import com.shuddhatype.core.ime.layout.KeyboardLayout
import com.shuddhatype.core.ime.layout.LayoutRequest
import com.shuddhatype.core.ime.layout.Layouts
import com.shuddhatype.core.theme.DisplaySpec
import com.shuddhatype.core.theme.KeyboardMetrics
import com.shuddhatype.core.theme.KeyboardMetricsCalculator
import com.shuddhatype.core.theme.KeyboardTheme

/**
 * The whole keyboard: suggestion strip, tools row, keys (or the emoji pad in their place) and
 * the key pop-up layer.
 *
 * Edge to edge: the background runs under the system navigation bar and the keys are kept above
 * it by padding taken from the window insets, so nothing is hidden behind the gesture handle,
 * the three-button bar or a display cut-out in landscape.
 */
class KeyboardRootView(context: Context) : FrameLayout(context) {
    val strip = SuggestionStripView(context)
    val chips = ChipRowView(context)
    val keys = KeyboardView(context)
    val emoji = EmojiPadView(context)
    private val overlay = KeyPreviewOverlay(context)
    private val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    private var theme: KeyboardTheme? = null
    private var appearance = AppearanceSettings()
    private var metrics: KeyboardMetrics? = null
    private var smallRow = false
    private var request: LayoutRequest? = null
    private var layout: KeyboardLayout? = null
    private val location = IntArray(2)
    private val ownLocation = IntArray(2)

    init {
        column.addView(strip, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        column.addView(chips, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        column.addView(keys, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        column.addView(emoji, LinearLayout.LayoutParams(MATCH_PARENT, 0))
        chips.visibility = GONE
        emoji.visibility = GONE
        addView(column, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(overlay, LayoutParams(MATCH_PARENT, MATCH_PARENT))

        ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left, 0, bars.right, bars.bottom)
            insets
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ViewCompat.requestApplyInsets(this)
    }

    /** The column decides the height; the pop-up layer is stretched over it. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val inner = MeasureSpec.makeMeasureSpec((width - paddingLeft - paddingRight).coerceAtLeast(0), MeasureSpec.EXACTLY)
        column.measure(inner, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        overlay.measure(inner, MeasureSpec.makeMeasureSpec(column.measuredHeight, MeasureSpec.EXACTLY))
        setMeasuredDimension(width, column.measuredHeight + paddingTop + paddingBottom)
    }

    fun setLook(theme: KeyboardTheme, appearance: AppearanceSettings) {
        this.theme = theme
        this.appearance = appearance
        metrics = null
        setBackgroundColor(theme.palette.background)
        applyLook()
    }

    val toolsShown: Boolean get() = chips.visibility == VISIBLE

    fun showTools(show: Boolean) {
        chips.visibility = if (show) VISIBLE else GONE
    }

    /** Shows the keys for [state]. Layouts are rebuilt only when the request really changes. */
    fun renderKeys(state: KeyboardViewState) {
        if (state.layout != request) {
            request = state.layout
            layout = Layouts.build(state.layout)
        }
        val keyLayout = layout ?: return
        val hasSmallRow = keyLayout.rows.any { it.heightFactor < 1f }
        if (hasSmallRow != smallRow || metrics == null) {
            smallRow = hasSmallRow
            metrics = null
            applyLook()
        }
        keys.setKeys(keyLayout, state.shift)
        showEmojiPad(state, keyLayout)
    }

    /**
     * The pad takes exactly the room of the keys it replaces, so the app above the keyboard
     * does not jump when the pad opens or closes.
     */
    private fun showEmojiPad(state: KeyboardViewState, keyLayout: KeyboardLayout) {
        val m = metrics ?: return
        val height = KeyFrames.heightOf(keyLayout, m.rowHeightPx, m.verticalPaddingPx)
        if (emoji.layoutParams.height != height) emoji.layoutParams = emoji.layoutParams.apply { this.height = height }
        emoji.setLabels(Layouts.lettersLabel(state.language), Layouts.spaceLabel(state.language))
        val open = state.emojiPad
        if (open == (emoji.visibility == VISIBLE)) return
        keys.visibility = if (open) GONE else VISIBLE
        emoji.visibility = if (open) VISIBLE else GONE
        overlay.hide()
        if (open) emoji.onOpened()
    }

    fun showPreview(frame: KeyFrame?) {
        if (frame == null) {
            overlay.hide()
            return
        }
        keys.getLocationInWindow(location)
        overlay.getLocationInWindow(ownLocation)
        overlay.show(frame, (location[0] - ownLocation[0]).toFloat(), (location[1] - ownLocation[1]).toFloat())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw) {
            // Rotation or a resized window: sizes depend on the screen.
            metrics = null
            post { applyLook() }
        }
    }

    private fun applyLook() {
        val look = theme ?: return
        val display = resources.displayMetrics
        val config = resources.configuration
        val spec = DisplaySpec(display.widthPixels, display.heightPixels, display.density, config.fontScale)
        val m = metrics ?: KeyboardMetricsCalculator.calculate(spec, appearance.copy(showNumberRow = smallRow), look.shape).also { metrics = it }
        strip.setLook(look, m)
        strip.layoutParams = strip.layoutParams.apply { height = m.stripHeightPx }
        chips.setLook(look, m)
        chips.layoutParams = chips.layoutParams.apply { height = m.stripHeightPx }
        keys.setLook(look, m)
        emoji.setLook(look, m)
        overlay.setLook(look, m)
        requestLayout()
    }
}
