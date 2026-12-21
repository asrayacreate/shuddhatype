package com.shuddhatype.feature.settings

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.shuddhatype.core.common.SafeLog
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What the Preeti page is holding: the pasted text, the result and what to say about them.
 *
 * It lives in the view model and in memory only. Turning the phone keeps the text; leaving the
 * settings screen forgets it. Nothing here is written to storage or put in saved state, so a
 * pasted document never outlives the screen it was pasted into.
 *
 * The two texts are Compose state, written at once on the main thread, because a text box whose
 * text arrives late through a flow drops letters and jumps its cursor.
 *
 * @param scope where conversions are started; every property is read and written on its thread
 * @param background where the converting itself runs, off the main thread
 * @param convert the engine; replaced only by tests
 */
@Stable
class ConverterState(
    private val scope: CoroutineScope,
    private val background: CoroutineDispatcher,
    private val convert: (ConvertDirection, String) -> Conversion = ConverterRules::convert,
) {
    var direction by mutableStateOf(ConvertDirection.TO_UNICODE)
        private set

    /** The text to convert. */
    var input by mutableStateOf("")
        private set

    /** The result. The user may correct it by hand before copying it. */
    var output by mutableStateOf("")
        private set

    /** What to say under the buttons, or null when there is nothing to say. */
    var problem by mutableStateOf<ConvertProblem?>(null)
        private set

    /** Signs in the last text converted to Preeti that the font has no key for. */
    var lacking by mutableStateOf("")
        private set

    /** True when the text above or the direction changed after the result below was made. */
    var outOfDate by mutableStateOf(false)
        private set

    /** True while a conversion is running. */
    var working by mutableStateOf(false)
        private set

    /** Counts finished conversions, so the page can bring each new result into view. */
    var results by mutableIntStateOf(0)
        private set

    /** Grows whenever the running conversion stops being wanted; its result is then dropped. */
    private var round = 0

    fun choose(way: ConvertDirection) {
        if (way == direction) return
        direction = way
        problem = null
        outOfDate = output.isNotEmpty()
    }

    /** Typing or pasting inside the upper box. A change that makes the text too long is refused. */
    fun editInput(text: String) {
        if (text.length > ConverterRules.MAX_INPUT) {
            problem = ConvertProblem.TOO_LONG
            return
        }
        input = text
        problem = null
        outOfDate = output.isNotEmpty()
    }

    /** Corrections made by hand in the result box. */
    fun editOutput(text: String) {
        if (text.length > ConverterRules.MAX_OUTPUT) return
        output = text
        problem = null
        if (text.isEmpty()) {
            outOfDate = false
            lacking = ""
        }
    }

    /**
     * The paste button: [clip] replaces the text and starts a new job. Text that can only be one
     * of the two kinds also sets the direction, so paste, convert, copy works without choosing.
     */
    fun paste(clip: String?) {
        when {
            clip.isNullOrBlank() -> problem = ConvertProblem.NOTHING_TO_PASTE
            clip.length > ConverterRules.MAX_INPUT -> problem = ConvertProblem.TOO_LONG
            else -> {
                abandonRunning()
                direction = ConverterRules.directionFor(clip, direction)
                input = clip
                forgetResult()
            }
        }
    }

    fun clear() {
        abandonRunning()
        input = ""
        forgetResult()
    }

    fun convert() {
        if (working) return
        val text = input
        val way = direction
        val refusal = ConverterRules.check(way, text)
        if (refusal != null) {
            problem = refusal
            return
        }
        problem = null
        working = true
        val mine = ++round
        scope.launch {
            val result = try {
                withContext(background) { convert(way, text) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed(e)
            } catch (e: StackOverflowError) {
                failed(e)
            }
            // Pasted over or cleared meanwhile: this result belongs to text that is gone.
            if (mine != round) return@launch
            working = false
            if (result == null) {
                problem = ConvertProblem.FAILED
                return@launch
            }
            output = result.text
            lacking = result.lacking
            // Typed in while it ran? Then the result is shown, and marked as no longer matching.
            outOfDate = input != text || direction != way
            results++
        }
    }

    /** The text the copy button should copy, or null (and a word about it) when there is none. */
    fun textToCopy(): String? {
        if (output.isEmpty()) {
            problem = ConvertProblem.NOTHING_TO_COPY
            return null
        }
        problem = null
        return output
    }

    private fun forgetResult() {
        output = ""
        lacking = ""
        outOfDate = false
        problem = null
    }

    private fun abandonRunning() {
        round++
        working = false
    }

    /** Only the kind of fault is logged: its message could quote the text being converted. */
    private fun failed(fault: Throwable): Conversion? {
        SafeLog.w(TAG) { "Conversion failed: " + fault.javaClass.simpleName }
        return null
    }

    private companion object {
        const val TAG = "ConverterState"
    }
}
