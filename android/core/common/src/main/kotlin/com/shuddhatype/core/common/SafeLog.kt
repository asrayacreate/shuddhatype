package com.shuddhatype.core.common

/**
 * Logging that cannot leak what the user types.
 *
 * Rule for the whole code base: typed text, suggestions, clipboard content and translations are
 * never logged. Pass lengths, counts and timings instead, or wrap a value in [redact].
 * Release builds install no sink, so these calls cost a branch and nothing else.
 */
object SafeLog {
    fun interface Sink {
        fun log(priority: Priority, tag: String, message: String, error: Throwable?)
    }

    enum class Priority { DEBUG, INFO, WARN, ERROR }

    @Volatile
    var sink: Sink? = null

    inline fun d(tag: String, message: () -> String) = emit(Priority.DEBUG, tag, null, message)

    inline fun i(tag: String, message: () -> String) = emit(Priority.INFO, tag, null, message)

    inline fun w(tag: String, error: Throwable? = null, message: () -> String) =
        emit(Priority.WARN, tag, error, message)

    inline fun e(tag: String, error: Throwable? = null, message: () -> String) =
        emit(Priority.ERROR, tag, error, message)

    inline fun emit(priority: Priority, tag: String, error: Throwable?, message: () -> String) {
        val target = sink ?: return
        target.log(priority, tag, message(), error)
    }

    /** Describes a piece of user text without revealing it. */
    fun redact(text: CharSequence?): String = if (text == null) "<null>" else "<${text.length} chars>"
}
