package com.shuddhatype.feature.settings

import com.shuddhatype.core.nepali.Preeti

/** Which way the converter page turns text. */
enum class ConvertDirection {
    /** Text typed for the Preeti font, into Unicode. */
    TO_UNICODE,

    /** Unicode text, into the keys the Preeti font draws it with. */
    TO_PREETI,
}

/** Why the converter page cannot do what was asked, in terms the page can explain. */
enum class ConvertProblem {
    /** There is nothing to convert yet. */
    EMPTY,

    /** Preeti to Unicode was asked for, but the text is in Unicode already. */
    ALREADY_UNICODE,

    /** Preeti to Unicode was asked for, but the text holds nothing the Preeti font draws. */
    NOT_PREETI,

    /** Unicode to Preeti was asked for, but the text holds no Devanagari. */
    NO_DEVANAGARI,

    /** More than one go takes. */
    TOO_LONG,

    /** The clipboard is empty, or holds a picture or a file. */
    NOTHING_TO_PASTE,

    /** Copy was tapped while the result box was empty. */
    NOTHING_TO_COPY,

    /** The text could not be converted: a fault of the app, said plainly instead of a crash. */
    FAILED,
}

/** A converted text, and the signs in what went in that the Preeti font has no key for. */
data class Conversion(val text: String, val lacking: String = "")

/** What the converter page decides, kept free of Android so that it can be tested on its own. */
object ConverterRules {
    /**
     * The most one go takes, about ten printed pages. The engine could take far more; the limit
     * is there because a text box holding much more than this is slow on a small phone.
     */
    const val MAX_INPUT = 30_000

    /** One Preeti key can stand for several Unicode characters, so a result may outgrow what went in. */
    const val MAX_OUTPUT = MAX_INPUT * 4

    /** Null when [input] can be converted in [direction], otherwise why not. */
    fun check(direction: ConvertDirection, input: String): ConvertProblem? = when {
        input.isBlank() -> ConvertProblem.EMPTY
        input.length > MAX_INPUT -> ConvertProblem.TOO_LONG
        direction == ConvertDirection.TO_UNICODE && !Preeti.looksLikePreeti(input) ->
            if (Preeti.looksLikeUnicode(input)) ConvertProblem.ALREADY_UNICODE else ConvertProblem.NOT_PREETI
        direction == ConvertDirection.TO_PREETI && !Preeti.looksLikeUnicode(input) -> ConvertProblem.NO_DEVANAGARI
        else -> null
    }

    fun convert(direction: ConvertDirection, input: String): Conversion = when (direction) {
        ConvertDirection.TO_UNICODE -> Conversion(Preeti.toUnicode(input))
        ConvertDirection.TO_PREETI -> Conversion(Preeti.fromUnicode(input), Preeti.signsPreetiLacks(input))
    }

    /**
     * The direction pasted text asks for. Only text that leaves no doubt changes [current]:
     * Devanagari without one Latin letter is Unicode, and Preeti keys without any Devanagari are
     * Preeti. A mix of the two could be either, so the choice already made stands.
     */
    fun directionFor(text: String, current: ConvertDirection): ConvertDirection {
        val unicode = Preeti.looksLikeUnicode(text)
        val latinLetters = text.any { it in 'a'..'z' || it in 'A'..'Z' }
        return when {
            unicode && !latinLetters -> ConvertDirection.TO_PREETI
            !unicode && Preeti.looksLikePreeti(text) -> ConvertDirection.TO_UNICODE
            else -> current
        }
    }

    /** The signs the font lacks, set apart so that each can be told from the next: `# * &`. */
    fun spaced(lacking: String): String = lacking.toList().joinToString(" ")
}
