package com.shuddhatype.core.ime.view

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.shuddhatype.core.ime.layout.KeyIcon
import com.shuddhatype.core.ime.layout.ShiftState

/** Icons on the strip and action bar. */
enum class StripIcon { MENU, MIC, CLOSE }

/**
 * Draws the keyboard's few icons as simple line shapes. Drawing them by hand keeps the keyboard
 * free of icon fonts and image files, and they follow the theme colour like any label.
 * Not thread-safe: one instance per view, used only while drawing.
 */
internal class IconPainter {
    private val path = Path()
    private val rect = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun draw(canvas: Canvas, icon: KeyIcon, cx: Float, cy: Float, size: Float, color: Int, shift: ShiftState = ShiftState.OFF) {
        val h = size / 2
        prepare(size, color)
        path.rewind()
        when (icon) {
            KeyIcon.SHIFT -> {
                path.moveTo(cx, cy - h)
                path.lineTo(cx + h, cy)
                path.lineTo(cx + h * 0.45f, cy)
                path.lineTo(cx + h * 0.45f, cy + h * 0.7f)
                path.lineTo(cx - h * 0.45f, cy + h * 0.7f)
                path.lineTo(cx - h * 0.45f, cy)
                path.lineTo(cx - h, cy)
                path.close()
                if (shift != ShiftState.OFF) paint.style = Paint.Style.FILL_AND_STROKE
                canvas.drawPath(path, paint)
                if (shift == ShiftState.LOCKED) {
                    paint.style = Paint.Style.STROKE
                    canvas.drawLine(cx - h * 0.45f, cy + h * 1.05f, cx + h * 0.45f, cy + h * 1.05f, paint)
                }
                return
            }
            KeyIcon.BACKSPACE -> {
                path.moveTo(cx - h, cy)
                path.lineTo(cx - h * 0.35f, cy - h * 0.65f)
                path.lineTo(cx + h, cy - h * 0.65f)
                path.lineTo(cx + h, cy + h * 0.65f)
                path.lineTo(cx - h * 0.35f, cy + h * 0.65f)
                path.close()
                path.moveTo(cx + h * 0.05f, cy - h * 0.28f)
                path.lineTo(cx + h * 0.6f, cy + h * 0.28f)
                path.moveTo(cx + h * 0.6f, cy - h * 0.28f)
                path.lineTo(cx + h * 0.05f, cy + h * 0.28f)
            }
            KeyIcon.ENTER -> {
                path.moveTo(cx + h * 0.8f, cy - h * 0.6f)
                path.lineTo(cx + h * 0.8f, cy + h * 0.2f)
                path.lineTo(cx - h * 0.75f, cy + h * 0.2f)
                path.moveTo(cx - h * 0.3f, cy - h * 0.25f)
                path.lineTo(cx - h * 0.75f, cy + h * 0.2f)
                path.lineTo(cx - h * 0.3f, cy + h * 0.65f)
            }
            KeyIcon.SEARCH -> {
                path.addCircle(cx - h * 0.15f, cy - h * 0.15f, h * 0.55f, Path.Direction.CW)
                path.moveTo(cx + h * 0.27f, cy + h * 0.27f)
                path.lineTo(cx + h * 0.8f, cy + h * 0.8f)
            }
            KeyIcon.GO -> {
                path.moveTo(cx - h * 0.8f, cy)
                path.lineTo(cx + h * 0.8f, cy)
                path.moveTo(cx + h * 0.25f, cy - h * 0.55f)
                path.lineTo(cx + h * 0.8f, cy)
                path.lineTo(cx + h * 0.25f, cy + h * 0.55f)
            }
            KeyIcon.DONE -> {
                path.moveTo(cx - h * 0.7f, cy)
                path.lineTo(cx - h * 0.2f, cy + h * 0.5f)
                path.lineTo(cx + h * 0.75f, cy - h * 0.5f)
            }
            KeyIcon.LANGUAGE -> {
                val r = h * 0.85f
                path.addCircle(cx, cy, r, Path.Direction.CW)
                rect.set(cx - r * 0.45f, cy - r, cx + r * 0.45f, cy + r)
                path.addOval(rect, Path.Direction.CW)
                path.moveTo(cx - r, cy)
                path.lineTo(cx + r, cy)
            }
        }
        canvas.drawPath(path, paint)
    }

    fun draw(canvas: Canvas, icon: StripIcon, cx: Float, cy: Float, size: Float, color: Int, filled: Boolean = false) {
        val h = size / 2
        prepare(size, color)
        path.rewind()
        when (icon) {
            StripIcon.MENU -> {
                val r = h * 0.3f
                val d = h * 0.5f
                paint.style = Paint.Style.FILL
                canvas.drawCircle(cx - d, cy - d, r, paint)
                canvas.drawCircle(cx + d, cy - d, r, paint)
                canvas.drawCircle(cx - d, cy + d, r, paint)
                canvas.drawCircle(cx + d, cy + d, r, paint)
                return
            }
            StripIcon.MIC -> {
                rect.set(cx - h * 0.3f, cy - h * 0.9f, cx + h * 0.3f, cy + h * 0.15f)
                if (filled) paint.style = Paint.Style.FILL_AND_STROKE
                canvas.drawRoundRect(rect, h * 0.3f, h * 0.3f, paint)
                paint.style = Paint.Style.STROKE
                rect.set(cx - h * 0.6f, cy - h * 0.5f, cx + h * 0.6f, cy + h * 0.5f)
                canvas.drawArc(rect, 0f, 180f, false, paint)
                path.moveTo(cx, cy + h * 0.5f)
                path.lineTo(cx, cy + h * 0.9f)
                path.moveTo(cx - h * 0.35f, cy + h * 0.9f)
                path.lineTo(cx + h * 0.35f, cy + h * 0.9f)
            }
            StripIcon.CLOSE -> {
                path.moveTo(cx - h * 0.6f, cy - h * 0.6f)
                path.lineTo(cx + h * 0.6f, cy + h * 0.6f)
                path.moveTo(cx + h * 0.6f, cy - h * 0.6f)
                path.lineTo(cx - h * 0.6f, cy + h * 0.6f)
            }
        }
        canvas.drawPath(path, paint)
    }

    private fun prepare(size: Float, color: Int) {
        paint.color = color
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (size * 0.09f).coerceAtLeast(2f)
    }
}
