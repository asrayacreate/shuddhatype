package com.shuddhatype.core.ime.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.shuddhatype.core.ime.R
import com.shuddhatype.core.ime.emoji.EmojiCatalog
import com.shuddhatype.core.ime.emoji.EmojiTab
import com.shuddhatype.core.ime.layout.KeyAction
import com.shuddhatype.core.ime.layout.Layer
import com.shuddhatype.core.theme.KeyboardMetrics
import com.shuddhatype.core.theme.KeyboardTheme

/**
 * The emoji pad, shown in place of the keys: a row of picture tabs, the emoji of the chosen
 * tab (or the word stickers, on the first tab), and a bar with the way back, a space and a
 * delete key. It decides nothing about text: every tap goes to [Listener].
 */
class EmojiPadView(context: Context) : LinearLayout(context) {

    interface Listener : StickerPadView.Listener {
        fun onEmoji(emoji: String)

        /** The way back, the space bar or the delete key of the pad. */
        fun onPadKey(action: KeyAction)
    }

    var listener: Listener? = null
        set(value) {
            field = value
            stickers.listener = value
        }

    private val tabRow = LinearLayout(context).apply { orientation = HORIZONTAL }
    private val tabViews = LinkedHashMap<EmojiTab, TextView>()
    private val grid = LinearLayout(context).apply { orientation = VERTICAL }
    private val scroller = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        isFillViewport = true
    }
    private val stickers = StickerPadView(context)
    private val content = FrameLayout(context)
    private val bar = LinearLayout(context).apply { orientation = HORIZONTAL }
    private val backKey = barKey(R.string.ime_key_letters)
    private val spaceKey = barKey(R.string.ime_key_space)
    private val deleteKey = barKey(R.string.ime_key_backspace).apply { text = DELETE_LABEL }

    private var theme: KeyboardTheme? = null
    private var metrics: KeyboardMetrics? = null

    /** Newest first, as last told by the keyboard. */
    private var recent: List<String> = emptyList()

    /** What the recents tab shows now. Not reordered under the finger while the tab is open. */
    private var shownRecent: List<String> = emptyList()
    private var current: EmojiTab = EmojiTab.Group(0)
    private var built: Pair<EmojiTab, List<String>>? = null

    private val timers = Handler(Looper.getMainLooper())
    private val repeatDelete = object : Runnable {
        override fun run() {
            // Stops by itself if the finger's lift was never reported (the pad was closed under it).
            if (!deleteKey.isPressed || !isShown) return
            listener?.onPadKey(KeyAction.Backspace)
            timers.postDelayed(this, REPEAT_INTERVAL_MILLIS)
            stickersFollowSoon()
        }
    }

    /** The space and delete keys change the line a sticker is made of; the sticker tab follows. */
    private val followText = Runnable { if (current == EmojiTab.Stickers && isShown) stickers.refresh() }

    init {
        orientation = VERTICAL
        EmojiCatalog.TABS.forEach { tab ->
            val view = TextView(context).apply {
                text = EmojiCatalog.iconOf(tab)
                gravity = Gravity.CENTER
                includeFontPadding = false
                contentDescription = context.getString(descriptionOf(tab))
                isClickable = true
                isFocusable = true
                setOnClickListener { show(tab) }
            }
            tabViews[tab] = view
            tabRow.addView(view, LayoutParams(0, MATCH_PARENT, 1f))
        }
        addView(tabRow, LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        scroller.addView(grid, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        content.addView(scroller, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        content.addView(stickers, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        stickers.visibility = GONE
        addView(content, LayoutParams(MATCH_PARENT, 0, 1f))

        bar.addView(backKey, LayoutParams(0, MATCH_PARENT, BACK_WEIGHT))
        bar.addView(spaceKey, LayoutParams(0, MATCH_PARENT, SPACE_WEIGHT))
        bar.addView(deleteKey, LayoutParams(0, MATCH_PARENT, DELETE_WEIGHT))
        addView(bar, LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        wireBar()
    }

    @SuppressLint("ClickableViewAccessibility") // TalkBack is served by the click listener below.
    private fun wireBar() {
        backKey.setOnClickListener { listener?.onPadKey(KeyAction.ShowLayer(Layer.LETTERS)) }
        spaceKey.setOnClickListener {
            listener?.onPadKey(KeyAction.Space)
            stickersFollowSoon()
        }
        // Held down, the delete key goes on deleting, like the one on the letters.
        deleteKey.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.isPressed = true
                    listener?.onPadKey(KeyAction.Backspace)
                    timers.removeCallbacks(repeatDelete)
                    timers.postDelayed(repeatDelete, REPEAT_START_MILLIS)
                    stickersFollowSoon()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false
                    timers.removeCallbacks(repeatDelete)
                }
            }
            true
        }
        // TalkBack presses with a click, not with a touch.
        deleteKey.setOnClickListener {
            listener?.onPadKey(KeyAction.Backspace)
            stickersFollowSoon()
        }
    }

    /** Once the keys have rested: redrawing eight previews for every repeat of delete would stutter. */
    private fun stickersFollowSoon() {
        if (current != EmojiTab.Stickers) return
        timers.removeCallbacks(followText)
        timers.postDelayed(followText, FOLLOW_TEXT_MILLIS)
    }

    override fun onDetachedFromWindow() {
        timers.removeCallbacks(repeatDelete)
        timers.removeCallbacks(followText)
        stickers.close()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != VISIBLE) {
            timers.removeCallbacks(repeatDelete)
            timers.removeCallbacks(followText)
            deleteKey.isPressed = false
            // A hidden pad holds no pictures.
            stickers.close()
        } else {
            // Shown again on the sticker tab without being opened anew (the window came back):
            // its previews were let go, so they are drawn again. Posted, so that a pad which is
            // being opened, and moves to another tab at once, draws nothing first.
            post { if (current == EmojiTab.Stickers && isShown && !stickers.isOpen) stickers.open() }
        }
    }

    fun setLook(theme: KeyboardTheme, metrics: KeyboardMetrics) {
        if (theme == this.theme && metrics == this.metrics) return
        this.theme = theme
        this.metrics = metrics
        val palette = theme.palette
        setBackgroundColor(palette.background)
        tabRow.setBackgroundColor(palette.functionKeyBackground)
        tabRow.layoutParams = tabRow.layoutParams.apply { height = (metrics.rowHeightPx * TAB_ROW_SHARE).toInt() }
        tabViews.values.forEach { it.setTextSize(TypedValue.COMPLEX_UNIT_PX, metrics.rowHeightPx * TAB_ICON_SHARE) }
        // The bar stands exactly where the bottom row of keys stands, so the space bar does not
        // move when the pad opens.
        bar.layoutParams = bar.layoutParams.apply { height = metrics.rowHeightPx + metrics.verticalPaddingPx }
        val inset = metrics.keyGapPx / 2
        bar.setPadding(inset, 0, inset, metrics.verticalPaddingPx)
        styleBarKey(backKey, palette.functionKeyBackground, palette.functionKeyLabel, metrics.latinLabel.sizePx * BAR_LABEL_SCALE)
        styleBarKey(spaceKey, palette.keyBackground, palette.keyHint, metrics.hint.sizePx * SPACE_LABEL_BOOST)
        styleBarKey(deleteKey, palette.functionKeyBackground, palette.functionKeyLabel, metrics.latinLabel.sizePx)
        paintTabs()
        stickers.setLook(theme, metrics)
        built = null
        buildGrid()
    }

    /** What the way-back key and the space bar say: the same as on the keys they stand for. */
    fun setLabels(back: String, space: String) {
        if (backKey.text.toString() != back) backKey.text = back
        if (spaceKey.text.toString() != space) spaceKey.text = space
    }

    /** The emoji used lately, newest first. */
    fun setRecent(recent: List<String>) {
        this.recent = recent
        // An empty tab has nothing under the finger to move, so it may fill at once.
        if (current == EmojiTab.Recent && shownRecent.isEmpty()) {
            shownRecent = recent
            buildGrid()
        }
    }

    /** Called each time the pad is opened: it starts on what was used lately, or on the faces. */
    fun onOpened() {
        shownRecent = recent
        show(EmojiCatalog.openingTab(recent))
    }

    private fun show(tab: EmojiTab) {
        current = tab
        if (tab == EmojiTab.Recent) shownRecent = recent
        paintTabs()
        val words = tab == EmojiTab.Stickers
        scroller.visibility = if (words) GONE else VISIBLE
        stickers.visibility = if (words) VISIBLE else GONE
        if (words) {
            stickers.open()
        } else {
            stickers.close()
            buildGrid()
            scroller.scrollTo(0, 0)
        }
    }

    private fun paintTabs() {
        val palette = theme?.palette ?: return
        // The chosen tab takes the pad's own background, so it reads as joined to the emoji below it.
        for ((tab, view) in tabViews) view.setBackgroundColor(if (tab == current) palette.background else palette.functionKeyBackground)
        for ((tab, view) in tabViews) view.isSelected = tab == current
    }

    private fun buildGrid() {
        if (current == EmojiTab.Stickers) return
        val look = theme ?: return
        val m = metrics ?: return
        val items = EmojiCatalog.emojiOf(current, shownRecent).filter(::canDraw)
        val wanted = current to items
        if (wanted == built) return
        built = wanted
        grid.removeAllViews()
        if (items.isEmpty()) {
            grid.addView(
                TextView(context).apply {
                    text = context.getString(R.string.ime_emoji_recent_empty)
                    gravity = Gravity.CENTER
                    setTextColor(look.palette.keyHint)
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, m.suggestion.sizePx * EMPTY_TEXT_SCALE)
                    val pad = m.rowHeightPx / 3
                    setPadding(pad, pad, pad, pad)
                },
                LayoutParams(MATCH_PARENT, WRAP_CONTENT),
            )
            return
        }
        val cellHeight = (m.rowHeightPx * CELL_HEIGHT_SHARE).toInt()
        val size = m.rowHeightPx * EMOJI_SIZE_SHARE
        items.chunked(EmojiCatalog.COLUMNS).forEach { rowItems ->
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            rowItems.forEach { emoji -> row.addView(cell(emoji, size), LayoutParams(0, cellHeight, 1f)) }
            // The last row is filled up, so its emoji keep the width of the others.
            repeat(EmojiCatalog.COLUMNS - rowItems.size) { row.addView(View(context), LayoutParams(0, 1, 1f)) }
            grid.addView(row, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
    }

    private fun cell(emoji: String, sizePx: Float) = TextView(context).apply {
        text = emoji
        gravity = Gravity.CENTER
        includeFontPadding = false
        setTextColor(theme?.palette?.keyLabel ?: 0)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx)
        isClickable = true
        isFocusable = true
        useRipple()
        setOnClickListener { listener?.onEmoji(emoji) }
    }

    private fun barKey(description: Int) = TextView(context).apply {
        gravity = Gravity.CENTER
        maxLines = 1
        includeFontPadding = false
        contentDescription = context.getString(description)
        isClickable = true
        isFocusable = true
    }

    private fun styleBarKey(view: TextView, background: Int, label: Int, sizePx: Float) {
        val look = theme ?: return
        val m = metrics ?: return
        val inset = m.keyGapPx / 2
        view.layoutParams = (view.layoutParams as LayoutParams).apply { setMargins(inset, inset, inset, inset) }
        view.setTextColor(label)
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx)
        view.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), keyShape(look.palette.keyBackgroundPressed, look, m))
            addState(intArrayOf(), keyShape(background, look, m))
        }
    }

    private fun keyShape(color: Int, look: KeyboardTheme, m: KeyboardMetrics) = GradientDrawable().apply {
        cornerRadius = m.cornerRadiusPx
        setColor(color)
        if (m.borderWidthPx > 0f) setStroke(m.borderWidthPx.toInt().coerceAtLeast(1), look.palette.keyBorder)
    }

    private fun descriptionOf(tab: EmojiTab): Int = when (tab) {
        EmojiTab.Stickers -> R.string.ime_emoji_tab_stickers
        EmojiTab.Recent -> R.string.ime_emoji_tab_recent
        is EmojiTab.Group -> GROUP_NAMES[tab.index]
    }

    private companion object {
        const val DELETE_LABEL = "⌫"
        const val BACK_WEIGHT = 2f
        const val SPACE_WEIGHT = 5f
        const val DELETE_WEIGHT = 2f
        const val TAB_ROW_SHARE = 0.78f
        const val TAB_ICON_SHARE = 0.36f
        const val CELL_HEIGHT_SHARE = 0.9f
        const val EMOJI_SIZE_SHARE = 0.5f
        const val BAR_LABEL_SCALE = 0.72f
        const val SPACE_LABEL_BOOST = 1.25f
        const val EMPTY_TEXT_SCALE = 0.9f
        const val REPEAT_START_MILLIS = 380L
        const val REPEAT_INTERVAL_MILLIS = 70L
        const val FOLLOW_TEXT_MILLIS = 320L

        /** In the order of [EmojiCatalog.GROUPS]. */
        val GROUP_NAMES = intArrayOf(
            R.string.ime_emoji_tab_faces,
            R.string.ime_emoji_tab_hands,
            R.string.ime_emoji_tab_nature,
            R.string.ime_emoji_tab_food,
            R.string.ime_emoji_tab_places,
            R.string.ime_emoji_tab_signs,
        )

        private val probe = Paint()
        private val drawable = HashMap<String, Boolean>()

        /**
         * False for an emoji this phone's font does not have: an older phone would show an empty
         * box in its place, and a box cannot be told from another box.
         */
        fun canDraw(emoji: String): Boolean = drawable.getOrPut(emoji) {
            try {
                probe.hasGlyph(emoji)
            } catch (_: RuntimeException) {
                true
            }
        }
    }
}
