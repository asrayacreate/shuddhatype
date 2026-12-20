package com.shuddhatype.core.ime.layout

import com.shuddhatype.core.gesture.KeyAnchor
import com.shuddhatype.core.gesture.KeyboardGeometry
import kotlin.math.abs

/** One key and the touch cell it owns, in the keyboard view's pixels. */
data class KeyFrame(
    val key: Key,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val centerX: Float get() = (left + right) / 2
    val centerY: Float get() = (top + bottom) / 2
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/**
 * Where every key of a layout sits for one view size. Cells touch each other, so a finger that
 * lands in the gap between two keys still hits the nearer one; the view draws each key a little
 * smaller than its cell.
 */
class KeyFrames private constructor(
    val layout: KeyboardLayout,
    val frames: List<KeyFrame>,
    private val rows: List<RowSpan>,
    val widthPx: Int,
    val heightPx: Int,
    /** Width of one key unit. */
    val unitWidth: Float,
) {
    private class RowSpan(val top: Float, val bottom: Float, val first: Int, val end: Int)

    /** The key for a touch at (x, y): the row is chosen by y, then the nearest key in it. */
    fun keyAt(x: Float, y: Float): KeyFrame? {
        if (rows.isEmpty()) return null
        val row = rows.firstOrNull { y < it.bottom } ?: rows.last()
        var best: KeyFrame? = null
        var bestDistance = Float.MAX_VALUE
        for (index in row.first until row.end) {
            val frame = frames[index]
            if (x >= frame.left && x < frame.right) return frame
            val distance = if (x < frame.left) frame.left - x else x - frame.right
            if (distance < bestDistance) {
                bestDistance = abs(distance)
                best = frame
            }
        }
        return best
    }

    /** Centres of the a-z keys for glide typing, or null when this layout has no Latin letters. */
    fun glideGeometry(): KeyboardGeometry? {
        val anchors = frames.mapNotNull { frame ->
            val text = (frame.key.action as? KeyAction.Input)?.text ?: return@mapNotNull null
            val letter = text.singleOrNull()?.lowercaseChar() ?: return@mapNotNull null
            if (letter in 'a'..'z') KeyAnchor(letter, frame.centerX, frame.centerY) else null
        }
        if (anchors.size < 26) return null
        val letterRowHeight = frames.first { (it.key.action as? KeyAction.Input)?.text?.singleOrNull()?.isLetter() == true }.height
        return KeyboardGeometry(anchors, unitWidth, letterRowHeight)
    }

    companion object {
        fun build(
            layout: KeyboardLayout,
            widthPx: Int,
            rowHeightPx: Int,
            verticalPaddingPx: Int,
            horizontalPaddingPx: Int,
        ): KeyFrames {
            val unit = (widthPx - 2 * horizontalPaddingPx).coerceAtLeast(1) / layout.columns
            val frames = ArrayList<KeyFrame>()
            val spans = ArrayList<RowSpan>()
            var top = verticalPaddingPx.toFloat()
            for (row in layout.rows) {
                val height = rowHeight(row, rowHeightPx).toFloat()
                val used = row.keys.sumOf { it.weight.toDouble() }.toFloat()
                val spare = (layout.columns - used).coerceAtLeast(0f)
                val stretchKeys = row.keys.count { it.stretch }
                // A short row without a stretch key (a s d f ...) is centred.
                var x = horizontalPaddingPx + if (stretchKeys == 0) spare / 2 * unit else 0f
                val first = frames.size
                for (key in row.keys) {
                    val units = key.weight + if (key.stretch) spare / stretchKeys else 0f
                    val width = units * unit
                    frames += KeyFrame(key, x, top, x + width, top + height)
                    x += width
                }
                spans += RowSpan(top, top + height, first, frames.size)
                top += height
            }
            return KeyFrames(layout, frames, spans, widthPx, top.toInt() + verticalPaddingPx, unit)
        }

        /** Height the keys of [layout] need, so the view can measure itself before it is laid out. */
        fun heightOf(layout: KeyboardLayout, rowHeightPx: Int, verticalPaddingPx: Int): Int =
            layout.rows.sumOf { rowHeight(it, rowHeightPx) } + 2 * verticalPaddingPx

        private fun rowHeight(row: KeyRow, rowHeightPx: Int): Int = (rowHeightPx * row.heightFactor).toInt()
    }
}
