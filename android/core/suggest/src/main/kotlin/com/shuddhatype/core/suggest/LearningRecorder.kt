package com.shuddhatype.core.suggest

import com.shuddhatype.core.common.SafeLog
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Applies learning to the in-memory model at once (so the next suggestion already reflects it)
 * and writes it to disk in batches on [ioDispatcher], so a keystroke never waits for the disk.
 * Pending events are flushed when [scope] is cancelled.
 */
class LearningRecorder(
    private val model: PersonalModel,
    private val store: PersonalModelStore,
    scope: CoroutineScope,
    ioDispatcher: CoroutineDispatcher,
    private val batchWindowMillis: Long = 2_000,
    private val maxBatch: Int = 200,
) {
    private val pending = Channel<LearningEvent>(Channel.UNLIMITED)

    init {
        scope.launch(ioDispatcher) {
            val batch = ArrayList<LearningEvent>()
            try {
                while (true) {
                    batch += pending.receive()
                    withTimeoutOrNull(batchWindowMillis) {
                        while (batch.size < maxBatch) batch += pending.receive()
                    }
                    write(batch)
                }
            } finally {
                withContext(NonCancellable) {
                    while (true) batch += pending.tryReceive().getOrNull() ?: break
                    write(batch)
                }
            }
        }
    }

    /** Call on the main thread after a word is committed. Never blocks. */
    fun onWordCommitted(word: String, previous: String?, phoneticKey: String?) {
        model.learn(word, previous, phoneticKey).forEach { pending.trySend(it) }
    }

    private suspend fun write(batch: MutableList<LearningEvent>) {
        if (batch.isEmpty()) return
        try {
            store.apply(batch.toList())
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            SafeLog.w(TAG, e) { "Persisting ${batch.size} learning events failed" }
        } finally {
            batch.clear()
        }
    }

    private companion object {
        const val TAG = "LearningRecorder"
    }
}
