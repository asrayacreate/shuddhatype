package com.shuddhatype.core.ime.input

import com.shuddhatype.core.ime.privacy.EnterAction

/**
 * The few things the keyboard does to the text field. The real one talks to the app's
 * InputConnection; unit tests use an in-memory field, so the typing rules are tested on the JVM.
 */
interface EditorBridge {
    /** Shows [text] as the word being typed; it replaces the previous composing text. */
    fun setComposingText(text: CharSequence)

    /** Inserts [text] for good; it replaces the composing text if there is one. */
    fun commitText(text: CharSequence)

    /** Keeps the composing text in the field and stops treating it as unfinished. */
    fun finishComposing()

    /** Deletes [length] UTF-16 units before the cursor. */
    fun deleteBeforeCursor(length: Int)

    /** One backspace: removes the selection, or the character before the cursor. */
    fun sendBackspace()

    /** Up to [length] UTF-16 units before the cursor; empty when the editor will not say. */
    fun textBeforeCursor(length: Int): String

    /** Performs the field's action (search, send, next ...) or inserts a new line. */
    fun performEnter(action: EnterAction)

    /** True when the field wants the next letter capitalised (start of a sentence). */
    fun wantsCapital(): Boolean

    /** Moves the cursor [steps] characters; negative is towards the start. */
    fun moveCursor(steps: Int)

    /** Groups several edits so the app sees them as one. */
    fun beginBatch() {}

    fun endBatch() {}
}

inline fun EditorBridge.batch(block: () -> Unit) {
    beginBatch()
    try {
        block()
    } finally {
        endBatch()
    }
}
