package com.shuddhatype.core.ime.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper
import com.shuddhatype.core.common.TextClassifier
import com.shuddhatype.core.gesture.GesturePoint
import com.shuddhatype.core.ime.R
import com.shuddhatype.core.ime.layout.Key
import com.shuddhatype.core.ime.layout.KeyAction
import com.shuddhatype.core.ime.layout.KeyFrame
import com.shuddhatype.core.ime.layout.KeyFrames
import com.shuddhatype.core.ime.layout.KeyStyle
import com.shuddhatype.core.ime.layout.KeyboardLayout
import com.shuddhatype.core.ime.layout.Layer
import com.shuddhatype.core.ime.layout.ShiftState
import com.shuddhatype.core.theme.KeyboardMetrics
import com.shuddhatype.core.theme.KeyboardMetricsCalculator
import com.shuddhatype.core.theme.KeyboardTheme
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Draws the keys and turns touches into key presses, glides and space-bar swipes. One flat view
 * instead of a view per key: a keyboard is redrawn on every press, so cheap drawing matters.
 * It decides nothing about text; everything goes to [Listener].
 */
class KeyboardView(context: Context) : View(context) {

    interface Listener {
        /** A finger went down on a key: time for the click and the vibration. */
        fun onPress(action: KeyAction)

        fun onKey(action: KeyAction)

        /** A glide ended. [fallback] is the key under the finger when it lifted. */
        fun onGlide(points: List<GesturePoint>, fallback: KeyAction?)

        fun onSpaceSwipe(steps: Int)

        fun onSpaceLongPress()

        /** Show the pop-up for [frame], or hide it when null. */
        fun onPreview(frame: KeyFrame?)

        /** Keys moved (new layout, rotation, height change). */
        fun onFramesChanged(frames: KeyFrames)
    }

    var listener: Listener? = null
    var glideEnabled = false
    var showTrail = true
    var cursorControl = true
    var showHints = true
    var previewEnabled = true

    /** False for a keyboard that is only shown as a picture (the preview in settings). */
    var interactive = true

    private var layout: KeyboardLayout? = null
    private var frames: KeyFrames? = null
    private var theme: KeyboardTheme? = null
    private var metrics: KeyboardMetrics? = null
    private var shift = ShiftState.OFF

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val trail = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val trailPath = Path()
    private val keyRect = RectF()
    private val icons = IconPainter()

    private class Touch(val id: Int, var frame: KeyFrame, val downX: Float, val downY: Float) {
        var consumed = false
        var swiping = false
        var swipeSteps = 0
    }

    private val touches = ArrayList<Touch>(4)
    private var glideTouch: Touch? = null
    private var gliding = false
    private val glidePoints = ArrayList<GesturePoint>(128)
    private var longPressTouch: Touch? = null
    private var repeatTouch: Touch? = null

    private val timers = Handler(Looper.getMainLooper())
    private val longPress = Runnable { onLongPress() }
    private val repeat = object : Runnable {
        override fun run() {
            if (repeatTouch == null) return
            listener?.onKey(KeyAction.Backspace)
            timers.postDelayed(this, REPEAT_INTERVAL_MILLIS)
        }
    }
    // Every letter has a symbol on a hold, so a short hold must not fire: a slow, careful press
    // has to give the letter. A longer delay set in the phone's accessibility settings is kept.
    private val longPressMillis = ViewConfiguration.getLongPressTimeout().toLong().coerceAtLeast(MIN_LONG_PRESS_MILLIS)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    private val access = KeyAccess()

    init {
        ViewCompat.setAccessibilityDelegate(this, access)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    fun setLook(theme: KeyboardTheme, metrics: KeyboardMetrics) {
        if (theme == this.theme && metrics == this.metrics) return
        this.theme = theme
        this.metrics = metrics
        trail.color = theme.palette.gestureTrail
        trail.strokeWidth = metrics.keyGapPx * 1.6f
        frames = null
        requestLayout()
        invalidate()
    }

    fun setKeys(layout: KeyboardLayout, shift: ShiftState) {
        if (layout !== this.layout) {
            val sameHeight = this.layout?.rows?.map { it.heightFactor } == layout.rows.map { it.heightFactor }
            this.layout = layout
            frames = null
            if (!sameHeight) requestLayout()
        }
        this.shift = shift
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val keys = layout
        val m = metrics
        val height = if (keys != null && m != null) KeyFrames.heightOf(keys, m.rowHeightPx, m.verticalPaddingPx) else 0
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        frames = null
    }

    private fun frames(): KeyFrames? {
        frames?.let { return it }
        val keys = layout ?: return null
        val m = metrics ?: return null
        if (width == 0) return null
        val built = KeyFrames.build(keys, width, m.rowHeightPx, m.verticalPaddingPx, m.keyGapPx / 2)
        frames = built
        access.invalidateRoot()
        listener?.onFramesChanged(built)
        return built
    }

    // ---- Drawing ---------------------------------------------------------------------------

    override fun onDraw(canvas: Canvas) {
        val f = frames() ?: return
        val look = theme ?: return
        val m = metrics ?: return
        val inset = m.keyGapPx / 2f
        for (frame in f.frames) drawKey(canvas, frame, look, m, inset)
        if (gliding && showTrail && glidePoints.size > 1) {
            trailPath.rewind()
            trailPath.moveTo(glidePoints[0].x, glidePoints[0].y)
            for (i in 1 until glidePoints.size) trailPath.lineTo(glidePoints[i].x, glidePoints[i].y)
            canvas.drawPath(trailPath, trail)
        }
    }

    private fun drawKey(canvas: Canvas, frame: KeyFrame, look: KeyboardTheme, m: KeyboardMetrics, inset: Float) {
        val key = frame.key
        val palette = look.palette
        keyRect.set(frame.left + inset, frame.top + inset, frame.right - inset, frame.bottom - inset)
        val pressed = !gliding && touches.any { it.frame === frame && (!it.consumed || it === repeatTouch) }
        val shiftOn = key.action == KeyAction.Shift && shift != ShiftState.OFF

        if (m.elevationPx > 0f && !pressed) {
            fill.color = palette.keyShadow
            keyRect.offset(0f, m.elevationPx)
            canvas.drawRoundRect(keyRect, m.cornerRadiusPx, m.cornerRadiusPx, fill)
            keyRect.offset(0f, -m.elevationPx)
        }
        fill.color = when {
            pressed -> palette.keyBackgroundPressed
            key.style == KeyStyle.ACTION -> palette.actionKeyBackground
            key.style == KeyStyle.FUNCTION -> palette.functionKeyBackground
            else -> palette.keyBackground
        }
        canvas.drawRoundRect(keyRect, m.cornerRadiusPx, m.cornerRadiusPx, fill)
        if (m.borderWidthPx > 0f) {
            stroke.color = palette.keyBorder
            stroke.strokeWidth = m.borderWidthPx
            canvas.drawRoundRect(keyRect, m.cornerRadiusPx, m.cornerRadiusPx, stroke)
        }

        val labelColor = when (key.style) {
            KeyStyle.ACTION -> palette.actionKeyLabel
            KeyStyle.FUNCTION -> palette.functionKeyLabel
            else -> palette.keyLabel
        }
        val icon = key.icon
        if (icon != null) {
            val size = minOf(keyRect.width(), keyRect.height()) * ICON_SHARE
            icons.draw(canvas, icon, keyRect.centerX(), keyRect.centerY(), size, if (shiftOn) palette.stripHighlight else labelColor, shift)
            return
        }
        val label = key.label
        if (label.isEmpty()) return
        val hint = key.hint?.takeIf { showHints && key.style != KeyStyle.SPACE }
        val devanagari = TextClassifier.containsDevanagari(label)
        val base = if (devanagari) m.devanagariLabel.sizePx else m.latinLabel.sizePx
        val points = label.codePointCount(0, label.length)
        val size = when {
            key.style == KeyStyle.SPACE -> m.hint.sizePx * SPACE_LABEL_BOOST
            // The flag on the mode key is a picture: full size, shrunk below only if it must.
            Character.isSupplementaryCodePoint(label.codePointAt(0)) -> base
            key.style == KeyStyle.FUNCTION && points > 1 -> base * FUNCTION_LABEL_SCALE
            points > 3 || (points > 2 && !devanagari) -> base * LONG_LABEL_SCALE
            else -> base
        }
        text.textSize = size
        val room = keyRect.width() - 2 * inset
        val wide = text.measureText(label)
        if (wide > room && wide > 0f) text.textSize = size * room / wide
        text.color = if (key.style == KeyStyle.SPACE) palette.keyHint else labelColor
        val metricsFont = text.fontMetrics
        // A label under a hint sits a little lower, as far as its own marks leave room for.
        val lineHeight = text.textSize * if (devanagari) KeyboardMetricsCalculator.DEVANAGARI_LINE_HEIGHT else KeyboardMetricsCalculator.LATIN_LINE_HEIGHT
        val spare = ((keyRect.height() - lineHeight) / 2).coerceAtLeast(0f)
        val drop = if (hint != null) minOf(m.hint.sizePx * HINT_LABEL_DROP, spare) else 0f
        canvas.drawText(label, keyRect.centerX(), keyRect.centerY() + drop - (metricsFont.ascent + metricsFont.descent) / 2, text)

        if (hint != null) {
            text.textSize = m.hint.sizePx
            text.color = palette.keyHint
            canvas.drawText(hint, keyRect.right - m.hint.sizePx * 0.75f, keyRect.top + m.hint.sizePx * 1.15f, text)
        }
    }

    // ---- Touch -----------------------------------------------------------------------------

    @Suppress("ClickableViewAccessibility") // TalkBack users are served by KeyAccess below.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!interactive) return false
        val f = frames() ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> down(f, event, event.actionIndex)
            MotionEvent.ACTION_MOVE -> for (i in 0 until event.pointerCount) move(f, event, i)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> up(f, event, event.actionIndex)
            MotionEvent.ACTION_CANCEL -> cancelTouches()
        }
        return true
    }

    private fun down(f: KeyFrames, event: MotionEvent, index: Int) {
        if (gliding) return
        // Two-thumb typing: the next finger often lands before the last one lifts.
        for (i in touches.indices) fire(touches[i])
        val x = event.getX(index)
        val y = event.getY(index)
        val frame = f.keyAt(x, y) ?: return
        val touch = Touch(event.getPointerId(index), frame, x, y)
        touches += touch
        val key = frame.key
        listener?.onPress(key.action)
        stopTimers()
        if (key.repeatable) {
            touch.consumed = true
            repeatTouch = touch
            listener?.onKey(key.action)
            timers.postDelayed(repeat, REPEAT_START_MILLIS)
        } else {
            longPressTouch = touch
            timers.postDelayed(longPress, longPressMillis)
        }
        glideTouch = if (glideEnabled && touches.size == 1 && isLetter(key)) touch else null
        glidePoints.clear()
        if (glideTouch != null) glidePoints += GesturePoint(x, y, event.eventTime)
        preview(touch)
        invalidate()
    }

    private fun move(f: KeyFrames, event: MotionEvent, index: Int) {
        val touch = find(event.getPointerId(index)) ?: return
        val x = event.getX(index)
        val y = event.getY(index)
        if (touch === glideTouch) {
            if (glidePoints.size < MAX_GLIDE_POINTS) {
                for (h in 0 until event.historySize) {
                    glidePoints += GesturePoint(event.getHistoricalX(index, h), event.getHistoricalY(index, h), event.getHistoricalEventTime(h))
                }
                glidePoints += GesturePoint(x, y, event.eventTime)
            }
            if (!gliding) {
                val far = hypot(x - touch.downX, y - touch.downY) > f.unitWidth * GLIDE_START_KEYS
                val over = f.keyAt(x, y)
                if (far && over != null && over !== touch.frame && isLetter(over.key)) {
                    gliding = true
                    touch.consumed = true
                    stopTimers()
                    listener?.onPreview(null)
                }
            }
            if (gliding) {
                invalidate()
                return
            }
        }
        if (touch.frame.key.action == KeyAction.Space && cursorControl) {
            val dx = x - touch.downX
            if (!touch.swiping && abs(dx) > touchSlop * SWIPE_SLOP_FACTOR) {
                touch.swiping = true
                touch.consumed = true
                stopTimers()
            }
            if (touch.swiping) {
                val steps = (dx / (f.unitWidth * SWIPE_STEP_KEYS)).toInt()
                if (steps != touch.swipeSteps) {
                    listener?.onSpaceSwipe(steps - touch.swipeSteps)
                    touch.swipeSteps = steps
                }
                return
            }
        }
        if (touch.consumed) return
        val over = f.keyAt(x, y) ?: return
        if (over !== touch.frame) {
            // The finger slid to the neighbouring key before lifting: that key is the one meant.
            touch.frame = over
            if (touch === longPressTouch) {
                timers.removeCallbacks(longPress)
                timers.postDelayed(longPress, longPressMillis)
            }
            preview(touch)
            invalidate()
        }
    }

    private fun up(f: KeyFrames, event: MotionEvent, index: Int) {
        val touch = find(event.getPointerId(index)) ?: return
        touches.remove(touch)
        if (touch === longPressTouch || touch === repeatTouch) stopTimers()
        if (touch === glideTouch) {
            glideTouch = null
            if (gliding) {
                gliding = false
                val points = ArrayList(glidePoints)
                glidePoints.clear()
                listener?.onGlide(points, f.keyAt(event.getX(index), event.getY(index))?.key?.action)
            }
        }
        fire(touch)
        listener?.onPreview(null)
        invalidate()
    }

    private fun fire(touch: Touch) {
        if (touch.consumed) return
        touch.consumed = true
        listener?.onKey(touch.frame.key.action)
    }

    private fun onLongPress() {
        val touch = longPressTouch ?: return
        longPressTouch = null
        if (touch.consumed || touch !in touches) return
        val key = touch.frame.key
        val held = key.longPress
        when {
            held != null -> {
                touch.consumed = true
                if (touch === glideTouch) glideTouch = null
                listener?.onPress(held)
                listener?.onKey(held)
            }
            key.action == KeyAction.Space -> {
                touch.consumed = true
                listener?.onSpaceLongPress()
            }
        }
        listener?.onPreview(null)
        invalidate()
    }

    private fun preview(touch: Touch) {
        val key = touch.frame.key
        val show = previewEnabled && key.style == KeyStyle.CHARACTER && key.action is KeyAction.Input
        listener?.onPreview(if (show) touch.frame else null)
    }

    private fun cancelTouches() {
        touches.clear()
        glideTouch = null
        gliding = false
        glidePoints.clear()
        stopTimers()
        listener?.onPreview(null)
        invalidate()
    }

    private fun stopTimers() {
        timers.removeCallbacks(longPress)
        timers.removeCallbacks(repeat)
        longPressTouch = null
        repeatTouch = null
    }

    private fun find(id: Int): Touch? = touches.firstOrNull { it.id == id }

    private fun isLetter(key: Key): Boolean {
        val typed = (key.action as? KeyAction.Input)?.text ?: return false
        return typed.length == 1 && TextClassifier.isLatinLetter(typed[0])
    }

    override fun onDetachedFromWindow() {
        // Pending timers hold this view; drop them so a hidden keyboard cannot fire or leak.
        cancelTouches()
        super.onDetachedFromWindow()
    }

    // ---- TalkBack --------------------------------------------------------------------------

    override fun dispatchHoverEvent(event: MotionEvent): Boolean = access.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    private fun describe(key: Key): CharSequence = when (val action = key.action) {
        is KeyAction.Input -> action.text
        KeyAction.Shift -> context.getString(R.string.ime_key_shift)
        KeyAction.Backspace -> context.getString(R.string.ime_key_backspace)
        KeyAction.Space -> context.getString(R.string.ime_key_space)
        KeyAction.Enter -> context.getString(R.string.ime_key_enter)
        KeyAction.NextLanguage -> context.getString(R.string.ime_key_language)
        KeyAction.Date -> context.getString(R.string.ime_key_date)
        KeyAction.Templates -> context.getString(R.string.ime_key_templates)
        KeyAction.Emoji -> context.getString(R.string.ime_key_emoji)
        is KeyAction.ShowLayer ->
            context.getString(if (action.layer == Layer.LETTERS) R.string.ime_key_letters else R.string.ime_key_symbols)
    }

    /** Presents every key to accessibility services as its own button. */
    private inner class KeyAccess : ExploreByTouchHelper(this) {
        private val bounds = Rect()

        override fun getVirtualViewAt(x: Float, y: Float): Int {
            val f = frames() ?: return INVALID_ID
            val frame = f.keyAt(x, y) ?: return INVALID_ID
            return f.frames.indexOf(frame).takeIf { it >= 0 } ?: INVALID_ID
        }

        override fun getVisibleVirtualViews(virtualViewIds: MutableList<Int>) {
            val count = frames()?.frames?.size ?: 0
            for (i in 0 until count) virtualViewIds += i
        }

        override fun onPopulateNodeForVirtualView(virtualViewId: Int, node: AccessibilityNodeInfoCompat) {
            val frame = frames()?.frames?.getOrNull(virtualViewId)
            if (frame == null) {
                node.contentDescription = ""
                bounds.set(0, 0, 1, 1)
            } else {
                node.contentDescription = describe(frame.key)
                bounds.set(frame.left.toInt(), frame.top.toInt(), frame.right.toInt(), frame.bottom.toInt())
            }
            @Suppress("DEPRECATION") // The helper still reads the parent-relative bounds.
            node.setBoundsInParent(bounds)
            node.className = "android.widget.Button"
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
            if (frame?.key?.longPress != null) node.addAction(AccessibilityNodeInfoCompat.ACTION_LONG_CLICK)
        }

        override fun onPerformActionForVirtualView(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean {
            val key = frames()?.frames?.getOrNull(virtualViewId)?.key ?: return false
            val wanted = when (action) {
                AccessibilityNodeInfoCompat.ACTION_CLICK -> key.action
                AccessibilityNodeInfoCompat.ACTION_LONG_CLICK -> key.longPress ?: return false
                else -> return false
            }
            listener?.onPress(wanted)
            listener?.onKey(wanted)
            return true
        }
    }

    private companion object {
        const val REPEAT_START_MILLIS = 380L
        const val REPEAT_INTERVAL_MILLIS = 55L
        const val MAX_GLIDE_POINTS = 600
        const val GLIDE_START_KEYS = 0.7f
        const val SWIPE_SLOP_FACTOR = 2.5f
        const val SWIPE_STEP_KEYS = 0.45f
        const val ICON_SHARE = 0.42f
        const val LONG_LABEL_SCALE = 0.62f
        const val FUNCTION_LABEL_SCALE = 0.72f
        const val SPACE_LABEL_BOOST = 1.25f
        const val HINT_LABEL_DROP = 0.3f

        /** The classic keyboard settled on this after 320 ms let stray symbols through. */
        const val MIN_LONG_PRESS_MILLIS = 420L
    }
}
