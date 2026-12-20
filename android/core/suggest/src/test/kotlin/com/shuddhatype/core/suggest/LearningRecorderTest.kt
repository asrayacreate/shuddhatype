package com.shuddhatype.core.suggest

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LearningRecorderTest {

    private class FakeStore : PersonalModelStore {
        val batches = mutableListOf<List<LearningEvent>>()
        override suspend fun load() = PersonalSnapshot()
        override suspend fun apply(events: List<LearningEvent>) { batches += events }
        override suspend fun clearAll() = Unit
    }

    @Test fun batchesWritesAfterWindow() = runTest {
        val store = FakeStore()
        val io = StandardTestDispatcher(testScheduler)
        val model = PersonalModel(clock = { 0L })
        val recorder = LearningRecorder(model, store, backgroundScope, io, batchWindowMillis = 1_000)

        recorder.onWordCommitted("नमस्ते", previous = null, phoneticKey = "namaste")
        recorder.onWordCommitted("साथी", previous = "नमस्ते", phoneticKey = null)
        runCurrent()
        assertThat(store.batches).isEmpty()
        assertThat(model.wordScore("साथी")).isGreaterThan(0.0)

        advanceTimeBy(1_500)
        runCurrent()
        assertThat(store.batches).hasSize(1)
        assertThat(store.batches.single()).hasSize(4)
    }

    @Test fun pendingEventsAreFlushedOnCancel() = runTest {
        val store = FakeStore()
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
        val recorder = LearningRecorder(PersonalModel(clock = { 0L }), store, scope, StandardTestDispatcher(testScheduler), batchWindowMillis = 60_000)

        recorder.onWordCommitted("राम्रो", previous = null, phoneticKey = null)
        runCurrent()
        scope.cancel()
        advanceUntilIdle()
        assertThat(store.batches.flatten()).hasSize(1)
    }
}
