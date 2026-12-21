package com.shuddhatype.core.gesture

import kotlin.math.hypot
import kotlin.math.ln

/**
 * A word that can be glided: [spelling] is the letter path on the QWERTY keys, [output] is what
 * gets typed (the same word in English; the Devanagari word in Roman Nepali mode, e.g.
 * spelling "ramro", output "राम्रो").
 */
data class GlideWord(val output: String, val spelling: String, val frequency: Int)

data class GlideCandidate(val output: String, val spelling: String, val score: Double)

/**
 * Shape-and-location gesture decoder (in the spirit of SHARK2):
 *
 * 1. Prune: only words whose first and last letters are near the gesture's start and end.
 * 2. For each, build the ideal path through the key centres and resample both paths to the
 *    same number of points.
 * 3. Score = location channel (mean distance in key widths) + shape channel (distance after
 *    normalising position and size) + a word-frequency prior. Words whose keys the finger never
 *    passed near, or passed in the wrong order, are dropped.
 *
 * Immutable after construction and thread-safe; decode on a background dispatcher. A typical
 * gesture checks a few hundred templates in well under 10 ms.
 */
class GlideDecoder(
    private val geometry: KeyboardGeometry,
    words: Iterable<GlideWord>,
    private val config: Config = Config(),
) {
    data class Config(
        val samples: Int = 48,
        /** Location tolerance, in key widths. */
        val locationSigma: Float = 0.55f,
        /** Tolerance for the first and last touch point against the first and last key, in key widths. */
        val endpointSigma: Float = 0.5f,
        /** Shape tolerance, in normalised units. */
        val shapeSigma: Float = 0.18f,
        val frequencyWeight: Double = 0.35,
        /** How far from the gesture's ends a word's first and last key may be, in key widths. */
        val endpointRadius: Float = 1.25f,
        /** How close the gesture must pass to every key of a word, in key widths. */
        val passRadius: Float = 1.4f,
        /** Paths shorter than this, in key widths, are taps, not glides. */
        val minGestureLength: Float = 0.8f,
        /** Sample-index slack when checking that keys are visited in order. */
        val orderSlack: Int = 2,
    )

    private class Template(val word: GlideWord, val keys: CharArray)

    private val buckets: Map<Int, List<Template>>

    init {
        val map = HashMap<Int, MutableList<Template>>()
        for (w in words) {
            val keys = dedupe(w.spelling.lowercase())
            if (keys.size < 2 || keys.any { geometry.anchor(it) == null }) continue
            map.getOrPut(bucketKey(keys.first(), keys.last())) { ArrayList() } += Template(w, keys)
        }
        buckets = map
    }

    val templateCount: Int = buckets.values.sumOf { it.size }

    fun decode(points: List<GesturePoint>, limit: Int = 5): List<GlideCandidate> {
        if (points.size < 2 || limit <= 0) return emptyList()
        val kw = geometry.keyWidth
        val raw = Path(FloatArray(points.size) { points[it].x }, FloatArray(points.size) { points[it].y })
        if (raw.length() < config.minGestureLength * kw) return emptyList()

        val gesture = raw.resample(config.samples)
        val gestureShape = gesture.normalized()
        val first = points.first()
        val last = points.last()
        val starts = geometry.keysNear(first.x, first.y, config.endpointRadius * kw)
        val ends = geometry.keysNear(last.x, last.y, config.endpointRadius * kw)

        val scored = ArrayList<GlideCandidate>()
        for (s in starts) for (e in ends) {
            val bucket = buckets[bucketKey(s, e)] ?: continue
            for (template in bucket) score(template, gesture, gestureShape)?.let(scored::add)
        }
        return scored
            .sortedByDescending { it.score }
            .distinctBy { it.output }
            .take(limit)
    }

    private fun score(template: Template, gesture: Path, gestureShape: Path): GlideCandidate? {
        val kw = geometry.keyWidth
        val ideal = idealPath(template.keys)

        // Every key must be passed near, in order: each key is looked for after the previous
        // one, so repeated letters ("ramro", "namaste") match each visit in turn.
        var lastIndex = 0
        for (c in template.keys) {
            val a = geometry.anchor(c) ?: return null
            val (index, _) = gesture.firstApproach(a.x, a.y, lastIndex - config.orderSlack, config.passRadius * kw)
                ?: return null
            lastIndex = maxOf(lastIndex, index)
        }

        val resampled = ideal.resample(config.samples)
        val location = gesture.meanDistance(resampled) / kw
        val shape = gestureShape.meanDistance(resampled.normalized())
        // The finger lands on the first letter and lifts on the last: the strongest signals.
        val startGap = hypot(gesture.xs[0] - ideal.xs[0], gesture.ys[0] - ideal.ys[0]) / kw
        val endGap = hypot(
            gesture.xs[gesture.size - 1] - ideal.xs[ideal.size - 1],
            gesture.ys[gesture.size - 1] - ideal.ys[ideal.size - 1],
        ) / kw
        val score = -(location * location) / (2 * config.locationSigma * config.locationSigma) -
            (shape * shape) / (2 * config.shapeSigma * config.shapeSigma) -
            (startGap * startGap + endGap * endGap) / (2 * config.endpointSigma * config.endpointSigma) +
            config.frequencyWeight * ln(1.0 + template.word.frequency)
        return GlideCandidate(template.word.output, template.word.spelling, score)
    }

    private fun idealPath(keys: CharArray): Path {
        val xs = FloatArray(keys.size)
        val ys = FloatArray(keys.size)
        keys.forEachIndexed { i, c ->
            val a = geometry.anchor(c)!!
            xs[i] = a.x; ys[i] = a.y
        }
        return Path(xs, ys)
    }

    private fun dedupe(spelling: String): CharArray {
        val out = StringBuilder(spelling.length)
        for (c in spelling) if (c.isLetter() && (out.isEmpty() || out.last() != c)) out.append(c)
        return out.toString().toCharArray()
    }

    private fun bucketKey(first: Char, last: Char): Int = (first.code shl 16) or last.code
}
