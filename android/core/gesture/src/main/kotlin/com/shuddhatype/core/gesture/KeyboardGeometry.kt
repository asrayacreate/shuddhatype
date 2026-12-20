package com.shuddhatype.core.gesture

import kotlin.math.hypot

/** Centre of one letter key, in the keyboard view's pixel coordinates. */
data class KeyAnchor(val char: Char, val x: Float, val y: Float)

/**
 * Where the letter keys are. Rebuilt by the keyboard view after every layout pass (rotation,
 * height change, number row on/off) and handed to a new [GlideDecoder].
 */
class KeyboardGeometry(
    anchors: List<KeyAnchor>,
    val keyWidth: Float,
    val keyHeight: Float,
) {
    init {
        require(keyWidth > 0f && keyHeight > 0f) { "Key size must be positive" }
    }

    val anchors: List<KeyAnchor> = anchors.map { it.copy(char = it.char.lowercaseChar()) }
    private val byChar: Map<Char, KeyAnchor> = this.anchors.associateBy { it.char }

    fun anchor(c: Char): KeyAnchor? = byChar[c.lowercaseChar()]

    fun nearest(x: Float, y: Float): KeyAnchor? = anchors.minByOrNull { hypot(it.x - x, it.y - y) }

    /** Letters whose key centre lies within [radius] of (x, y); always includes the nearest key. */
    fun keysNear(x: Float, y: Float, radius: Float): Set<Char> {
        val out = HashSet<Char>()
        anchors.forEach { if (hypot(it.x - x, it.y - y) <= radius) out += it.char }
        nearest(x, y)?.let { out += it.char }
        return out
    }
}

data class GesturePoint(val x: Float, val y: Float, val timeMillis: Long)
