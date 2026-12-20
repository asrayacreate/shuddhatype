package com.shuddhatype.core.gesture

import kotlin.math.hypot
import kotlin.math.max

/** A polyline as parallel coordinate arrays (no per-point objects in the hot loop). */
internal class Path(val xs: FloatArray, val ys: FloatArray) {
    val size: Int get() = xs.size

    fun length(): Float {
        var total = 0f
        for (i in 1 until size) total += hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
        return total
    }

    /** [n] points spaced evenly along the path (the $1-recognizer resampling step). */
    fun resample(n: Int): Path {
        val outX = FloatArray(n)
        val outY = FloatArray(n)
        if (size == 1) {
            outX.fill(xs[0]); outY.fill(ys[0])
            return Path(outX, outY)
        }
        val total = length()
        if (total == 0f) {
            outX.fill(xs[0]); outY.fill(ys[0])
            return Path(outX, outY)
        }
        val step = total / (n - 1)
        outX[0] = xs[0]; outY[0] = ys[0]
        var written = 1
        var carried = 0f
        var px = xs[0]
        var py = ys[0]
        var i = 1
        while (i < size && written < n) {
            val qx = xs[i]
            val qy = ys[i]
            val seg = hypot(qx - px, qy - py)
            if (carried + seg >= step && seg > 0f) {
                val t = (step - carried) / seg
                px += t * (qx - px)
                py += t * (qy - py)
                outX[written] = px; outY[written] = py
                written++
                carried = 0f
            } else {
                carried += seg
                px = qx; py = qy
                i++
            }
        }
        while (written < n) {
            outX[written] = xs[size - 1]; outY[written] = ys[size - 1]
            written++
        }
        return Path(outX, outY)
    }

    /** Centred on its centroid and scaled so the larger bounding-box side is 1. */
    fun normalized(): Path {
        var cx = 0f
        var cy = 0f
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (i in 0 until size) {
            cx += xs[i]; cy += ys[i]
            if (xs[i] < minX) minX = xs[i]; if (xs[i] > maxX) maxX = xs[i]
            if (ys[i] < minY) minY = ys[i]; if (ys[i] > maxY) maxY = ys[i]
        }
        cx /= size; cy /= size
        val scale = max(maxX - minX, maxY - minY).takeIf { it > 1e-3f } ?: 1f
        return Path(FloatArray(size) { (xs[it] - cx) / scale }, FloatArray(size) { (ys[it] - cy) / scale })
    }

    fun meanDistance(other: Path): Float {
        var sum = 0f
        for (i in 0 until size) sum += hypot(xs[i] - other.xs[i], ys[i] - other.ys[i])
        return sum / size
    }

    /**
     * The gesture's first approach to (x, y) at or after index [from]: the first point within
     * [radius], then onwards while it keeps getting closer. Returns that index and distance, or
     * null if the path never comes within [radius]. Taking the first approach rather than the
     * global minimum lets a letter that occurs twice ("namaste") match each visit in turn.
     */
    fun firstApproach(x: Float, y: Float, from: Int, radius: Float): Pair<Int, Float>? {
        var i = from.coerceIn(0, size - 1)
        while (i < size && hypot(xs[i] - x, ys[i] - y) > radius) i++
        if (i == size) return null
        var best = i
        var bestDist = hypot(xs[i] - x, ys[i] - y)
        while (best + 1 < size) {
            val d = hypot(xs[best + 1] - x, ys[best + 1] - y)
            if (d > bestDist) break
            best++
            bestDist = d
        }
        return best to bestDist
    }
}
