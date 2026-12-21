package com.shuddhatype.feature.settings

import com.google.common.truth.Truth.assertThat
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import org.junit.Test

/** What the Preeti page holds, driven the way the page drives it: paste, convert, copy. */
class ConverterStateTest {
    /** Runs nothing until told to, so a test can act while a conversion is still under way. */
    private class HeldDispatcher : CoroutineDispatcher() {
        private val held = ArrayDeque<Runnable>()

        val waiting: Int get() = held.size

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            held += block
        }

        fun runAll() {
            while (held.isNotEmpty()) held.removeFirst().run()
        }
    }

    /** Conversions finish before [ConverterState.convert] returns. */
    private fun state(convert: (ConvertDirection, String) -> Conversion = ConverterRules::convert) =
        ConverterState(CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined, convert)

    private fun heldState(held: HeldDispatcher) = ConverterState(CoroutineScope(Dispatchers.Unconfined), held)

    @Test
    fun `starts empty, from Preeti to Unicode as the old app did`() {
        val state = state()
        assertThat(state.direction).isEqualTo(ConvertDirection.TO_UNICODE)
        assertThat(state.input).isEmpty()
        assertThat(state.output).isEmpty()
        assertThat(state.problem).isNull()
        assertThat(state.working).isFalse()
        assertThat(state.outOfDate).isFalse()
        assertThat(state.results).isEqualTo(0)
    }

    @Test
    fun `paste, convert, copy turns Preeti into Unicode`() {
        val state = state()
        state.paste("g]kfn")
        assertThat(state.input).isEqualTo("g]kfn")
        assertThat(state.output).isEmpty()

        state.convert()
        assertThat(state.output).isEqualTo("नेपाल")
        assertThat(state.problem).isNull()
        assertThat(state.working).isFalse()
        assertThat(state.outOfDate).isFalse()
        assertThat(state.results).isEqualTo(1)

        assertThat(state.textToCopy()).isEqualTo("नेपाल")
        assertThat(state.problem).isNull()
    }

    @Test
    fun `pasting Unicode turns the page round without a tap`() {
        val state = state()
        state.paste("मूल्य # १००")
        assertThat(state.direction).isEqualTo(ConvertDirection.TO_PREETI)

        state.convert()
        assertThat(state.output).isNotEmpty()
        assertThat(state.output.none { it in '\u0900'..'\u097F' }).isTrue()
        assertThat(state.lacking).isEqualTo("#")
        assertThat(state.problem).isNull()

        // And Preeti pasted next turns it back.
        state.paste("g]kfn")
        assertThat(state.direction).isEqualTo(ConvertDirection.TO_UNICODE)
        assertThat(state.output).isEmpty()
        assertThat(state.lacking).isEmpty()
    }

    @Test
    fun `pasting text that could be either keeps the chosen direction`() {
        val state = state()
        state.choose(ConvertDirection.TO_PREETI)
        state.paste("नेपाल Telecom को सूचना")
        assertThat(state.direction).isEqualTo(ConvertDirection.TO_PREETI)
        state.convert()
        // The English word is left for another font; the Nepali around it is converted.
        assertThat(state.output).contains("Telecom")
        assertThat(state.output).contains("g]kfn")
    }

    @Test
    fun `an empty clipboard says so and leaves the text alone`() {
        val state = state()
        state.paste("g]kfn")
        state.convert()

        state.paste(null)
        assertThat(state.problem).isEqualTo(ConvertProblem.NOTHING_TO_PASTE)
        state.paste("  \n ")
        assertThat(state.problem).isEqualTo(ConvertProblem.NOTHING_TO_PASTE)
        assertThat(state.input).isEqualTo("g]kfn")
        assertThat(state.output).isEqualTo("नेपाल")
    }

    @Test
    fun `text longer than one go takes is refused, pasted or typed`() {
        val state = state()
        state.paste("g]kfn")
        state.paste("g".repeat(ConverterRules.MAX_INPUT + 1))
        assertThat(state.problem).isEqualTo(ConvertProblem.TOO_LONG)
        assertThat(state.input).isEqualTo("g]kfn")

        state.editInput("g]kfn g]kfn")
        assertThat(state.problem).isNull()
        state.editInput("g".repeat(ConverterRules.MAX_INPUT + 1))
        assertThat(state.problem).isEqualTo(ConvertProblem.TOO_LONG)
        assertThat(state.input).isEqualTo("g]kfn g]kfn")

        // Exactly the limit is taken.
        state.editInput("g".repeat(ConverterRules.MAX_INPUT))
        assertThat(state.problem).isNull()
        assertThat(state.input).hasLength(ConverterRules.MAX_INPUT)
    }

    @Test
    fun `convert explains what is wrong and makes no result`() {
        val state = state()
        state.convert()
        assertThat(state.problem).isEqualTo(ConvertProblem.EMPTY)

        state.editInput("नेपाल")
        assertThat(state.problem).isNull()
        state.convert()
        assertThat(state.problem).isEqualTo(ConvertProblem.ALREADY_UNICODE)

        state.choose(ConvertDirection.TO_PREETI)
        assertThat(state.problem).isNull()
        state.editInput("hello")
        state.convert()
        assertThat(state.problem).isEqualTo(ConvertProblem.NO_DEVANAGARI)

        assertThat(state.output).isEmpty()
        assertThat(state.results).isEqualTo(0)
        assertThat(state.working).isFalse()
    }

    @Test
    fun `a change above marks the result below as out of date and keeps it`() {
        val state = state()
        state.paste("g]kfn")
        state.convert()

        state.editInput("g]kfn /")
        assertThat(state.outOfDate).isTrue()
        assertThat(state.output).isEqualTo("नेपाल")

        state.convert()
        assertThat(state.outOfDate).isFalse()
        assertThat(state.output).isEqualTo("नेपाल र")
        assertThat(state.results).isEqualTo(2)

        state.choose(ConvertDirection.TO_PREETI)
        assertThat(state.outOfDate).isTrue()
        state.choose(ConvertDirection.TO_PREETI)
        assertThat(state.outOfDate).isTrue()
    }

    @Test
    fun `before there is a result nothing is out of date`() {
        val state = state()
        state.editInput("g]kfn")
        state.choose(ConvertDirection.TO_PREETI)
        state.choose(ConvertDirection.TO_UNICODE)
        assertThat(state.outOfDate).isFalse()
    }

    @Test
    fun `corrections typed into the result are what gets copied`() {
        val state = state()
        state.paste("g]kfn")
        state.convert()

        state.editOutput("नेपाल।")
        assertThat(state.textToCopy()).isEqualTo("नेपाल।")
        // Correcting the result does not make it out of date: the text above is the same.
        assertThat(state.outOfDate).isFalse()
        assertThat(state.input).isEqualTo("g]kfn")
    }

    @Test
    fun `copy with an empty result asks for convert first`() {
        val state = state()
        assertThat(state.textToCopy()).isNull()
        assertThat(state.problem).isEqualTo(ConvertProblem.NOTHING_TO_COPY)

        // Typing anywhere takes the message away again.
        state.editOutput("क")
        assertThat(state.problem).isNull()
        assertThat(state.textToCopy()).isEqualTo("क")
    }

    @Test
    fun `emptying the result by hand drops the notes about it`() {
        val state = state()
        state.paste("मूल्य # १००")
        state.convert()
        state.editInput("मूल्य # १०० ")
        assertThat(state.outOfDate).isTrue()
        assertThat(state.lacking).isEqualTo("#")

        state.editOutput("")
        assertThat(state.outOfDate).isFalse()
        assertThat(state.lacking).isEmpty()
    }

    @Test
    fun `a result far longer than any conversion gives is not taken into the box`() {
        val state = state()
        state.editOutput("क")
        state.editOutput("क".repeat(ConverterRules.MAX_OUTPUT + 1))
        assertThat(state.output).isEqualTo("क")
    }

    @Test
    fun `clear empties both boxes and every note`() {
        val state = state()
        state.paste("मूल्य # १००")
        state.convert()
        state.editInput("मूल्य")
        state.textToCopy()

        state.clear()
        assertThat(state.input).isEmpty()
        assertThat(state.output).isEmpty()
        assertThat(state.lacking).isEmpty()
        assertThat(state.problem).isNull()
        assertThat(state.outOfDate).isFalse()
        // The direction is a choice, not text: it stays.
        assertThat(state.direction).isEqualTo(ConvertDirection.TO_PREETI)
    }

    @Test
    fun `the conversion runs off the caller's thread and one at a time`() {
        val held = HeldDispatcher()
        val state = heldState(held)
        state.paste("g]kfn")

        state.convert()
        assertThat(state.working).isTrue()
        assertThat(state.output).isEmpty()
        assertThat(held.waiting).isEqualTo(1)

        // A second tap while it runs starts nothing.
        state.convert()
        assertThat(held.waiting).isEqualTo(1)

        held.runAll()
        assertThat(state.working).isFalse()
        assertThat(state.output).isEqualTo("नेपाल")
        assertThat(state.results).isEqualTo(1)
    }

    @Test
    fun `a result for text that was pasted over is dropped`() {
        val held = HeldDispatcher()
        val state = heldState(held)
        state.paste("g]kfn")
        state.convert()

        state.paste("/fd")
        assertThat(state.working).isFalse()
        held.runAll()
        assertThat(state.output).isEmpty()
        assertThat(state.results).isEqualTo(0)

        // The new text converts as usual, and the old run cannot disturb it.
        state.convert()
        assertThat(state.working).isTrue()
        held.runAll()
        assertThat(state.output).isEqualTo("राम")
        assertThat(state.working).isFalse()
        assertThat(state.results).isEqualTo(1)
    }

    @Test
    fun `a result for text that was cleared is dropped`() {
        val held = HeldDispatcher()
        val state = heldState(held)
        state.paste("g]kfn")
        state.convert()

        state.clear()
        held.runAll()
        assertThat(state.input).isEmpty()
        assertThat(state.output).isEmpty()
        assertThat(state.working).isFalse()
    }

    @Test
    fun `typing while a conversion runs keeps the result and marks it out of date`() {
        val held = HeldDispatcher()
        val state = heldState(held)
        state.paste("g]kfn")
        state.convert()

        state.editInput("g]kfn /")
        held.runAll()
        assertThat(state.output).isEqualTo("नेपाल")
        assertThat(state.outOfDate).isTrue()
    }

    @Test
    fun `a fault in the engine is a message, not a crash`() {
        var calls = 0
        val state = state { way, text ->
            calls++
            if (calls == 1) throw IllegalStateException("quotes the text: $text") else ConverterRules.convert(way, text)
        }
        state.paste("g]kfn")
        state.convert()
        assertThat(state.problem).isEqualTo(ConvertProblem.FAILED)
        assertThat(state.working).isFalse()
        assertThat(state.output).isEmpty()
        assertThat(state.results).isEqualTo(0)

        // The page still works afterwards.
        state.convert()
        assertThat(state.problem).isNull()
        assertThat(state.output).isEqualTo("नेपाल")
    }

    @Test
    fun `a text too deep for the engine is a message too`() {
        val state = state { _, _ -> throw StackOverflowError() }
        state.paste("g]kfn")
        state.convert()
        assertThat(state.problem).isEqualTo(ConvertProblem.FAILED)
        assertThat(state.working).isFalse()
    }
}
