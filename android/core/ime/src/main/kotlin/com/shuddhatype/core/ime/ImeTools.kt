package com.shuddhatype.core.ime

import android.content.Context

/** The buttons on the keyboard's tools row. */
enum class ImeTool { VOICE, TRANSLATE, SHORTCUTS, INCOGNITO, SETTINGS }

/**
 * Lets the app give a tool its real behaviour without the keyboard module knowing about screens
 * or features that live elsewhere. The Application class implements [ImeToolHandlerProvider].
 * Voice, shortcuts and incognito are handled by the keyboard itself and are not offered here.
 */
interface ImeToolHandler {
    /**
     * @param fieldAllows false in a field where the tool must not run (the keyboard has already
     * decided this; the handler is only told so it can explain)
     * @return true when the tool was handled; false lets the keyboard show its default notice
     */
    fun onImeTool(tool: ImeTool, context: Context, fieldAllows: Boolean): Boolean
}

interface ImeToolHandlerProvider {
    val imeToolHandler: ImeToolHandler?
}

/** Intents the keyboard sends to its own app, never to another package. */
object ImeIntents {
    const val ACTION_SETTINGS = "com.shuddhatype.action.SETTINGS"
    const val ACTION_SHORTCUTS = "com.shuddhatype.action.SHORTCUTS"
}
