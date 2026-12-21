package com.shuddhatype.core.ime.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.shuddhatype.core.common.TextClassifier
import com.shuddhatype.core.ime.input.StripMode
import com.shuddhatype.core.ime.input.StripState
import com.shuddhatype.core.ime.layout.KeyFrame
import com.shuddhatype.core.theme.KeyboardMetrics
import com.shuddhatype.core.theme.KeyboardTheme

internal fun View.useRipple() {
    val value = TypedValue()
    if (context.theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)) {
        setBackgroundResource(value.resourceId)
    }
}

/** A small tappable icon on the strip. */
class IconButton(context: Context, private val icon: StripIcon) : View(context) {
    private val painter = IconPainter()
    var color: Int = 0
        set(value) {
            field = value
            invalidate()
        }
    var filled: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    init {
        isClickable = true
        isFocusable = true
        useRipple()
    }

    override fun onDraw(canvas: Canvas) {
        val size = minOf(width, height) * 0.42f
        painter.draw(canvas, icon, width / 2f, height / 2f, size, color, filled)
    }
}

/**
 * The row above the keys: a tools button, up to three suggestions (or a short notice) and the
 * microphone. Ready-made text such as an amount in words is too long for three cells, so it is
 * shown in a row that scrolls sideways. The view only shows what it is given and reports taps.
 */
class SuggestionStripView(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onSuggestionTapped(index: Int)
        fun onToolsTapped()
        fun onMicTapped()
    }

    var listener: Listener? = null

    private val tools = IconButton(context, StripIcon.MENU)
    private val mic = IconButton(context, StripIcon.MIC)
    private val cells = List(CELLS) { index ->
        TextView(context).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            isClickable = true
            isFocusable = true
            useRipple()
            setOnClickListener { listener?.onSuggestionTapped(index) }
        }
    }
    private val dividers = List(CELLS - 1) { View(context) }
    private val row = LinearLayout(context).apply { orientation = HORIZONTAL }
    private val choiceRow = LinearLayout(context).apply { orientation = HORIZONTAL }
    private val choiceScroll = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        // The faded edge tells the user there is more to the side.
        isHorizontalFadingEdgeEnabled = true
        setFadingEdgeLength((FADE_DP * resources.displayMetrics.density).toInt())
        visibility = GONE
    }
    private var shownChoices: List<String>? = null
    private val notice = TextView(context).apply {
        gravity = Gravity.CENTER
        // Two lines: a voice message with its code must be readable in full on a narrow phone.
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        setLineSpacing(0f, 0.92f)
    }

    private var theme: KeyboardTheme? = null
    private var metrics: KeyboardMetrics? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        cells.forEachIndexed { index, cell ->
            row.addView(cell, LayoutParams(0, MATCH_PARENT, 1f))
            if (index < dividers.size) row.addView(dividers[index], LayoutParams(1, MATCH_PARENT).apply { topMargin = 18; bottomMargin = 18 })
        }
        choiceScroll.addView(choiceRow, FrameLayout.LayoutParams(WRAP_CONTENT, MATCH_PARENT))
        val middle = FrameLayout(context)
        middle.addView(row, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        middle.addView(choiceScroll, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        middle.addView(notice, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(tools)
        addView(middle, LayoutParams(0, MATCH_PARENT, 1f))
        addView(mic)
        tools.setOnClickListener { listener?.onToolsTapped() }
        mic.setOnClickListener { listener?.onMicTapped() }
    }

    fun setDescriptions(tools: CharSequence, mic: CharSequence) {
        this.tools.contentDescription = tools
        this.mic.contentDescription = mic
    }

    fun setLook(theme: KeyboardTheme, metrics: KeyboardMetrics) {
        this.theme = theme
        this.metrics = metrics
        val palette = theme.palette
        setBackgroundColor(palette.stripBackground)
        tools.color = palette.stripText
        mic.color = palette.stripText
        dividers.forEach { it.setBackgroundColor(palette.divider) }
        notice.setTextColor(palette.stripText)
        notice.setTextSize(TypedValue.COMPLEX_UNIT_PX, metrics.suggestion.sizePx * 0.78f)
        val side = metrics.stripHeightPx
        tools.layoutParams = LayoutParams(side, side)
        mic.layoutParams = LayoutParams(side, side)
        // Colours and sizes changed: the choices are drawn again at the next render.
        shownChoices = null
    }

    /**
     * @param message a short notice (voice status, a hint) shown instead of suggestions
     * @param micActive the microphone is listening
     */
    fun render(state: StripState, message: CharSequence?, privateNotice: CharSequence, micVisible: Boolean, micActive: Boolean) {
        val look = theme ?: return
        val m = metrics ?: return
        val text = message ?: if (state.mode == StripMode.PRIVATE) privateNotice else null
        val choosing = text == null && state.mode == StripMode.CHOICES
        notice.visibility = if (text != null) VISIBLE else GONE
        row.visibility = if (text != null || choosing) GONE else VISIBLE
        choiceScroll.visibility = if (choosing) VISIBLE else GONE
        notice.text = text
        if (choosing) showChoices(state.choices, look, m) else shownChoices = null
        mic.visibility = if (micVisible) VISIBLE else INVISIBLE
        mic.filled = micActive
        mic.color = if (micActive) look.palette.stripHighlight else look.palette.stripText

        cells.forEachIndexed { index, cell ->
            val item = state.items.getOrNull(index)
            cell.text = item?.text.orEmpty()
            cell.isEnabled = item != null
            cell.isClickable = item != null
            if (item != null) {
                val devanagari = TextClassifier.containsDevanagari(item.text)
                cell.setTextSize(TypedValue.COMPLEX_UNIT_PX, if (devanagari) m.devanagariSuggestion.sizePx else m.suggestion.sizePx)
                val chosen = index == state.highlight
                cell.setTextColor(if (chosen) look.palette.stripHighlight else look.palette.stripText)
                cell.typeface = if (chosen) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
        }
        dividers.forEachIndexed { index, divider ->
            divider.visibility = if (state.items.size > index + 1) VISIBLE else INVISIBLE
        }
    }

    /** Rebuilt only when the texts change, so a re-render does not throw away the scroll position. */
    private fun showChoices(labels: List<String>, look: KeyboardTheme, m: KeyboardMetrics) {
        if (labels == shownChoices) return
        shownChoices = labels
        choiceRow.removeAllViews()
        val density = resources.displayMetrics.density
        val pad = (CHOICE_PAD_DP * density).toInt()
        labels.forEachIndexed { index, label ->
            if (index > 0) {
                val divider = View(context).apply { setBackgroundColor(look.palette.divider) }
                choiceRow.addView(divider, LayoutParams(1, MATCH_PARENT).apply { topMargin = 18; bottomMargin = 18 })
            }
            val cell = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                maxLines = 1
                includeFontPadding = false
                setPadding(pad, 0, pad, 0)
                val devanagari = TextClassifier.containsDevanagari(label)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, (if (devanagari) m.devanagariSuggestion.sizePx else m.suggestion.sizePx) * CHOICE_TEXT_SCALE)
                setTextColor(look.palette.stripText)
                isClickable = true
                isFocusable = true
                useRipple()
                setOnClickListener { listener?.onSuggestionTapped(index) }
            }
            choiceRow.addView(cell, LayoutParams(WRAP_CONTENT, MATCH_PARENT))
        }
        choiceScroll.scrollTo(0, 0)
    }

    private companion object {
        const val CELLS = 3
        const val FADE_DP = 20
        const val CHOICE_PAD_DP = 14

        /** A little smaller than a suggestion: these are whole phrases. */
        const val CHOICE_TEXT_SCALE = 0.92f
    }
}

/** One tappable label on the tools row. */
data class Chip(
    val id: String,
    val label: String,
    /** Drawn filled: the feature is switched on. */
    val active: Boolean = false,
    /** Drawn faded: not available in this field. Still tappable, so the user can be told why. */
    val available: Boolean = true,
)

/** A scrolling row of labelled buttons: the keyboard's tools, or the user's saved snippets. */
class ChipRowView(context: Context) : HorizontalScrollView(context) {
    var onChip: ((Chip) -> Unit)? = null

    private val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private var shown: List<Chip> = emptyList()
    private var theme: KeyboardTheme? = null
    private var metrics: KeyboardMetrics? = null

    init {
        isHorizontalScrollBarEnabled = false
        isFillViewport = true
        addView(row, LayoutParams(WRAP_CONTENT, MATCH_PARENT))
    }

    fun setLook(theme: KeyboardTheme, metrics: KeyboardMetrics) {
        if (theme == this.theme && metrics == this.metrics) return
        this.theme = theme
        this.metrics = metrics
        setBackgroundColor(theme.palette.stripBackground)
        val chips = shown
        shown = emptyList()
        render(chips)
    }

    fun render(chips: List<Chip>) {
        if (chips == shown) return
        val look = theme ?: return
        val m = metrics ?: return
        shown = chips
        row.removeAllViews()
        val density = resources.displayMetrics.density
        val pad = (12 * density).toInt()
        val gap = (6 * density).toInt()
        val height = (m.stripHeightPx * 0.74f).toInt()
        chips.forEach { chip ->
            val view = TextView(context).apply {
                text = chip.label
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = (220 * density).toInt()
                includeFontPadding = false
                setPadding(pad, 0, pad, 0)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, m.suggestion.sizePx * 0.82f)
                setTextColor(if (chip.active) look.palette.actionKeyLabel else look.palette.stripText)
                alpha = if (chip.available) 1f else 0.45f
                background = GradientDrawable().apply {
                    cornerRadius = height / 2f
                    if (chip.active) setColor(look.palette.actionKeyBackground) else setStroke((1 * density).toInt().coerceAtLeast(1), look.palette.divider)
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { onChip?.invoke(chip) }
            }
            row.addView(view, LinearLayout.LayoutParams(WRAP_CONTENT, height).apply { leftMargin = gap; rightMargin = gap })
        }
        scrollTo(0, 0)
    }
}

/** Draws the letter pop-up above the pressed key, over whatever is above the keys. Never touched. */
class KeyPreviewOverlay(context: Context) : View(context) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val bubble = RectF()
    private var label: String? = null
    private var theme: KeyboardTheme? = null
    private var metrics: KeyboardMetrics? = null

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setLook(theme: KeyboardTheme, metrics: KeyboardMetrics) {
        this.theme = theme
        this.metrics = metrics
        fill.color = theme.palette.popupBackground
        stroke.color = theme.palette.keyBorder
        stroke.strokeWidth = metrics.borderWidthPx.coerceAtLeast(1f)
        text.color = theme.palette.popupText
    }

    /** [frame] is in the keyboard view's coordinates; [offsetX]/[offsetY] place that view inside this one. */
    fun show(frame: KeyFrame, offsetX: Float, offsetY: Float) {
        val m = metrics ?: return
        val w = maxOf(frame.width * 1.25f, m.rowHeightPx * 0.9f)
        val h = m.rowHeightPx * 1.1f
        var left = offsetX + frame.centerX - w / 2
        left = left.coerceIn(0f, (width - w).coerceAtLeast(0f))
        val bottom = offsetY + frame.top + m.keyGapPx
        val top = (bottom - h).coerceAtLeast(0f)
        bubble.set(left, top, left + w, top + h)
        label = frame.key.label
        invalidate()
    }

    fun hide() {
        if (label == null) return
        label = null
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val shown = label ?: return
        val m = metrics ?: return
        canvas.drawRoundRect(bubble, m.cornerRadiusPx, m.cornerRadiusPx, fill)
        canvas.drawRoundRect(bubble, m.cornerRadiusPx, m.cornerRadiusPx, stroke)
        val devanagari = TextClassifier.containsDevanagari(shown)
        text.textSize = (if (devanagari) m.devanagariLabel.sizePx else m.latinLabel.sizePx) * 1.35f
        val wide = text.measureText(shown)
        if (wide > bubble.width() * 0.85f) text.textSize *= bubble.width() * 0.85f / wide
        val font = text.fontMetrics
        canvas.drawText(shown, bubble.centerX(), bubble.centerY() - (font.ascent + font.descent) / 2, text)
    }
}
