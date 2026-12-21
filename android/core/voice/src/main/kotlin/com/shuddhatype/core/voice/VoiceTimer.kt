package com.shuddhatype.core.voice

import android.os.Handler
import android.os.Looper

/** Runs something later on the main thread. Behind an interface so time can be faked in tests. */
fun interface VoiceTimer {
    fun schedule(delayMillis: Long, action: () -> Unit): Handle

    fun interface Handle {
        fun cancel()
    }

    companion object {
        /** Never fires: for callers that do not want time limits. */
        val NONE = VoiceTimer { _, _ -> Handle { } }
    }
}

/** [VoiceTimer] on the main thread's message queue. */
class MainThreadVoiceTimer : VoiceTimer {
    private val handler = Handler(Looper.getMainLooper())

    override fun schedule(delayMillis: Long, action: () -> Unit): VoiceTimer.Handle {
        val task = Runnable(action)
        handler.postDelayed(task, delayMillis)
        return VoiceTimer.Handle { handler.removeCallbacks(task) }
    }
}
