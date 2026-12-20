package com.shuddhatype.core.common

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Every coroutine in the keyboard picks its thread through this interface so that tests can
 * swap in a test dispatcher and so that the threading rules stay in one place:
 *
 * - [main]: InputConnection calls and View updates. Never block it; a key press must reach the
 *   editor in well under one frame.
 * - [default]: CPU work such as suggestion ranking, glide decoding and transliteration of long text.
 * - [io]: Room, DataStore, asset loading and network.
 */
interface DispatcherProvider {
    val main: CoroutineDispatcher
    val default: CoroutineDispatcher
    val io: CoroutineDispatcher
}

object DefaultDispatcherProvider : DispatcherProvider {
    override val main: CoroutineDispatcher get() = Dispatchers.Main.immediate
    override val default: CoroutineDispatcher get() = Dispatchers.Default
    override val io: CoroutineDispatcher get() = Dispatchers.IO
}
