package com.shuddhatype.data.storage

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File

/** Runs the real storage against real files in a temporary folder; no fakes in between. */
abstract class StorageTestBase {
    @get:Rule
    val temp = TemporaryFolder()

    @Volatile
    protected var now = 1_000L

    private var scope: CoroutineScope? = null

    /** Does not exist until the storage writes: creating it is part of what is tested. */
    protected val dir: File by lazy { File(temp.root, "shuddhatype") }

    /** Opens the storage, closing the previous one first, like the app restarting. */
    protected fun open(limits: PersonalModelLimits = PersonalModelLimits()): ShuddhaStorage {
        close()
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = newScope
        return ShuddhaStorage.create(dir, newScope, clock = { now }, limits = limits)
    }

    protected fun close() {
        val job = scope?.coroutineContext?.get(Job) ?: return
        runBlocking { job.cancelAndJoin() }
        scope = null
    }

    @After
    fun closeStorage() = close()

    protected fun storageTest(block: suspend () -> Unit) {
        runBlocking { withTimeout(30_000) { block() } }
    }

    protected fun file(name: String) = File(dir, name)

    /** The exact text on disk, or "" when the file was never written. */
    protected fun raw(name: String): String = file(name).let { if (it.exists()) it.readText() else "" }

    protected fun writeRaw(name: String, json: String) {
        dir.mkdirs()
        file(name).writeText(json)
    }
}
