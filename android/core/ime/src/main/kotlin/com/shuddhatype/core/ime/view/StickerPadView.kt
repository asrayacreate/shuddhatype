package com.shuddhatype.core.ime.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.shuddhatype.core.ime.R
import com.shuddhatype.core.ime.sticker.StickerMaker
import com.shuddhatype.core.ime.sticker.StickerText
import com.shuddhatype.core.theme.KeyboardMetrics
import com.shuddhatype.core.theme.KeyboardTheme

/**
 * The word-sticker tab of the emoji pad.
 *
 * Two ways in, and it always offers one of them:
 * - what was just written: the phrase is already in the message box, and asking for it a second
 *   time would be absurd;
 * - ready greetings (दशैं, तिहार, जन्मदिन ...), so the tab is never an empty screen that asks
 *   the user to do the work first.
 *
 * Both get their symbol and design from the words themselves: this view passes only the text
 * and [StickerMaker] decides what is drawn. The previews are small and drawn one per frame, so
 * opening the tab never holds up the keyboard. A tap sends the words and the design, not the
 * preview: the full-size picture is drawn afresh by whoever sends it.
 */
class StickerPadView(context: Context) : LinearLayout(context) {

    interface Listener {
        /** The line the cursor is on, or "" where it may not be read. */
        fun stickerSource(): String

        /** False where the text box takes no pictures: a sticker could not be sent from here. */
        fun stickersFit(): Boolean

        /** The user picked design [style] for [text]. */
        fun onStickerPicked(text: String, style: Int)
    }

    var listener: Listener? = null

    /** True while the tab is shown and holds previews. */
    val isOpen: Boolean get() = opened

    private val prompt = TextView(context).apply {
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
    }
    private val chips = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val chipScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
    private val designs = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val designScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }

    private var theme: KeyboardTheme? = null
    private var metrics: KeyboardMetrics? = null
    private var opened = false

    /** Whether this text box takes pictures, asked when the tab was opened. */
    private var fits = true

    /** The line in the message box, as last read. */
    private var typed = ""

    /** The words on the stickers shown. */
    private var text = ""
    private val chipViews = ArrayList<Pair<String, TextView>>()

    /** Goes up whenever the previews are started afresh; a drawing step of an older run stops. */
    private var run = 0

    init {
        orientation = VERTICAL
        addView(prompt, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        chipScroll.addView(chips, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        addView(chipScroll, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        designScroll.addView(designs, FrameLayout.LayoutParams(WRAP_CONTENT, MATCH_PARENT))
        addView(designScroll, LayoutParams(MATCH_PARENT, 0, 1f))
        // The previews are as tall as the room they get, which is known only after layout.
        designScroll.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (opened && bottom - top != oldBottom - oldTop) post { if (opened) buildDesigns() }
        }
    }

    fun setLook(theme: KeyboardTheme, metrics: KeyboardMetrics) {
        if (theme == this.theme && metrics == this.metrics) return
        this.theme = theme
        this.metrics = metrics
        setBackgroundColor(theme.palette.background)
        prompt.setTextColor(theme.palette.keyHint)
        prompt.setTextSize(TypedValue.COMPLEX_UNIT_PX, metrics.suggestion.sizePx * PROMPT_TEXT_SCALE)
        val gap = dp(PROMPT_GAP_DP)
        prompt.setPadding(dp(SIDE_PAD_DP), gap, dp(SIDE_PAD_DP), gap)
        if (opened) {
            buildChips()
            buildDesigns()
        }
    }

    /** Called every time the tab is shown: reads the message box afresh and draws. */
    fun open() {
        opened = true
        fits = listener?.stickersFit() ?: true
        typed = listener?.stickerSource()?.trim().orEmpty()
        // What the user wrote wins: they wrote it just now, on purpose.
        text = typed.ifEmpty { StickerMaker.PHRASES.first().text }
        buildChips()
        showPrompt()
        buildDesigns()
        chipScroll.scrollTo(0, 0)
    }

    /**
     * The line in the message box may have changed (the pad's own space and delete keys).
     * A sticker of the user's own words follows them; a chosen greeting stays chosen.
     */
    fun refresh() {
        if (!opened) return
        val now = listener?.stickerSource()?.trim().orEmpty()
        if (now == typed) return
        val ownWords = text == typed
        typed = now
        if (ownWords) text = typed.ifEmpty { StickerMaker.PHRASES.first().text }
        buildChips()
        showPrompt()
        if (ownWords) buildDesigns()
    }

    /** The tab was left: the previews are let go, so a hidden pad holds no pictures. */
    fun close() {
        if (!opened) return
        opened = false
        run++
        designs.removeAllViews()
        chips.removeAllViews()
        chipViews.clear()
        typed = ""
        text = ""
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Not during the layout pass that reported the size.
        post { fitPrompt() }
    }

    /**
     * The line above the greetings is given up on a short pad (landscape, or no digit row): the
     * previews need the room more. Where a sticker cannot be sent at all it always stays,
     * because then it is the one thing the user has to read.
     */
    private fun fitPrompt() {
        val wanted = if (!fits || height >= dp(MIN_HEIGHT_FOR_PROMPT_DP)) VISIBLE else GONE
        if (prompt.visibility != wanted) prompt.visibility = wanted
    }

    private fun select(words: String) {
        if (words == text) return
        text = words
        paintChips()
        showPrompt()
        buildDesigns()
    }

    private fun showPrompt() {
        prompt.text = if (fits) {
            context.getString(R.string.ime_sticker_prompt, StickerText.short(text, StickerText.PROMPT_CHARS))
        } else {
            context.getString(R.string.ime_sticker_not_here)
        }
        fitPrompt()
    }

    private fun buildChips() {
        val m = metrics ?: return
        chips.removeAllViews()
        chipViews.clear()
        val labels = ArrayList<Pair<String, String>>()
        if (typed.isNotEmpty()) labels += typed to StickerText.ownChip(typed)
        // A greeting the user typed themselves is listed once, as their own words.
        StickerMaker.PHRASES.forEach { if (it.text != typed) labels += it.text to StickerText.phraseChip(it) }
        val height = (m.stripHeightPx * CHIP_HEIGHT_SHARE).toInt()
        val pad = dp(CHIP_PAD_DP)
        val gap = dp(CHIP_GAP_DP)
        for ((words, label) in labels) {
            val view = TextView(context).apply {
                this.text = label
                gravity = Gravity.CENTER
                maxLines = 1
                includeFontPadding = false
                setPadding(pad, 0, pad, 0)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, m.suggestion.sizePx * CHIP_TEXT_SCALE)
                isClickable = true
                isFocusable = true
                setOnClickListener { select(words) }
            }
            chipViews += words to view
            chips.addView(view, LayoutParams(WRAP_CONTENT, height).apply { setMargins(gap, gap, gap, gap) })
        }
        paintChips()
    }

    /** Restyled in place: rebuilding the row would throw away how far it was scrolled. */
    private fun paintChips() {
        val look = theme ?: return
        val m = metrics ?: return
        val height = m.stripHeightPx * CHIP_HEIGHT_SHARE
        for ((words, view) in chipViews) {
            val chosen = words == text
            view.isSelected = chosen
            view.setTextColor(if (chosen) look.palette.actionKeyLabel else look.palette.stripText)
            view.background = GradientDrawable().apply {
                cornerRadius = height / 2f
                if (chosen) {
                    setColor(look.palette.actionKeyBackground)
                } else {
                    setColor(look.palette.keyBackground)
                    setStroke(dp(1).coerceAtLeast(1), look.palette.divider)
                }
            }
        }
    }

    private fun buildDesigns() {
        val current = ++run
        designs.removeAllViews()
        if (!opened || text.isEmpty()) return
        val room = designScroll.height
        // Not laid out yet: the layout listener calls again when the height is known.
        if (room <= 0) return
        val margin = dp(DESIGN_GAP_DP)
        val side = (room - 2 * margin).coerceIn(dp(MIN_DESIGN_DP), dp(MAX_DESIGN_DP))
        // The design that suits the words comes first; the rest still follow, because a colour
        // is a taste and the user's taste beats the table's.
        val order = StickerMaker.styleOrder(text)
        val words = text
        order.forEachIndexed { position, style ->
            val view = ImageView(context).apply {
                contentDescription = context.getString(R.string.ime_sticker_design, position + 1, StickerText.short(words))
                isClickable = true
                isFocusable = true
                setOnClickListener { listener?.onStickerPicked(words, style) }
            }
            designs.addView(view, LayoutParams(side, side).apply { leftMargin = margin; rightMargin = margin })
        }
        designScroll.scrollTo(0, 0)
        drawNext(current, words, order, 0, side)
    }

    /** One preview per frame. */
    private fun drawNext(current: Int, words: String, order: List<Int>, index: Int, side: Int) {
        if (current != run || index >= order.size) return
        val view = designs.getChildAt(index) as? ImageView ?: return
        val full = StickerMaker.render(words, order[index])
        if (full != null) {
            val small = Bitmap.createScaledBitmap(full, side, side, true)
            if (small !== full) full.recycle()
            view.setImageBitmap(small)
        }
        post { drawNext(current, words, order, index + 1, side) }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val SIDE_PAD_DP = 12
        const val PROMPT_GAP_DP = 4
        const val PROMPT_TEXT_SCALE = 0.74f
        const val CHIP_HEIGHT_SHARE = 0.72f
        const val CHIP_TEXT_SCALE = 0.8f
        const val CHIP_PAD_DP = 12
        const val CHIP_GAP_DP = 3
        const val DESIGN_GAP_DP = 4
        const val MIN_DESIGN_DP = 44
        const val MAX_DESIGN_DP = 132
        const val MIN_HEIGHT_FOR_PROMPT_DP = 150
    }
}
