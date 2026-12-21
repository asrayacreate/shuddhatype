package com.shuddhatype.core.ime.input

import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import com.shuddhatype.core.common.TextClassifier
import com.shuddhatype.core.ime.privacy.EnterAction
import kotlin.math.abs
import kotlin.math.min

/**
 * [EditorBridge] over the focused app's InputConnection. The connection is asked for afresh on
 * every call, never kept: it changes with every field and holding one would leak the app's view.
 */
class InputConnectionEditor(
    private val connection: () -> InputConnection?,
    private val editorInfo: () -> EditorInfo?,
    private val hasSelection: () -> Boolean,
    private val sendKey: (Int) -> Unit,
) : EditorBridge {

    override fun setComposingText(text: CharSequence) {
        connection()?.setComposingText(text, 1)
    }

    override fun commitText(text: CharSequence) {
        connection()?.commitText(text, 1)
    }

    override fun finishComposing() {
        connection()?.finishComposingText()
    }

    override fun deleteBeforeCursor(length: Int) {
        if (length > 0) connection()?.deleteSurroundingText(length, 0)
    }

    override fun sendBackspace() {
        val ic = connection() ?: return
        if (hasSelection()) {
            ic.commitText("", 1)
            return
        }
        val before = ic.getTextBeforeCursor(BACKSPACE_WINDOW, 0)
        if (before.isNullOrEmpty()) {
            // The editor will not show its text (or is empty): let it handle a real key press.
            sendKey(KeyEvent.KEYCODE_DEL)
            return
        }
        // One character, or the whole emoji when the text ends in one.
        ic.deleteSurroundingText(TextClassifier.backspaceLength(before), 0)
    }

    override fun textBeforeCursor(length: Int): String =
        if (length <= 0) "" else connection()?.getTextBeforeCursor(length, 0)?.toString().orEmpty()

    override fun performEnter(action: EnterAction) {
        val imeAction = action.imeAction
        if (imeAction != null) connection()?.performEditorAction(imeAction) else sendKey(KeyEvent.KEYCODE_ENTER)
    }

    override fun wantsCapital(): Boolean {
        val info = editorInfo() ?: return false
        return (connection()?.getCursorCapsMode(info.inputType) ?: 0) != 0
    }

    override fun moveCursor(steps: Int) {
        val key = if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        repeat(min(abs(steps), MAX_CURSOR_STEPS)) { sendKey(key) }
    }

    override fun beginBatch() {
        connection()?.beginBatchEdit()
    }

    override fun endBatch() {
        connection()?.endBatchEdit()
    }

    private companion object {
        const val MAX_CURSOR_STEPS = 12

        /** Enough to see the longest emoji whole: a family of four is eleven units. */
        const val BACKSPACE_WINDOW = 32
    }
}
