package com.shuddhatype.data.storage

import androidx.datastore.core.DataStore
import com.shuddhatype.core.common.SafeLog
import com.shuddhatype.core.suggest.Shortcut
import com.shuddhatype.core.suggest.ShortcutRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import java.io.IOException

@Serializable
internal data class ShortcutEntry(
    val id: Long,
    val trigger: String,
    val expansion: String,
    val uses: Int = 0,
)

@Serializable
internal data class ShortcutsFile(
    val version: Int = SHORTCUTS_VERSION,
    /** Ids are never reused, even after a delete, so an old id cannot point at a new shortcut. */
    val nextId: Long = 1,
    val items: List<ShortcutEntry> = emptyList(),
)

internal const val SHORTCUTS_VERSION = 1

sealed interface SaveShortcutResult {
    data class Saved(val id: Long) : SaveShortcutResult
    data class Rejected(val reason: ShortcutRejection) : SaveShortcutResult
}

/** Thrown by [FileShortcutRepository.upsert]. The message never contains the shortcut's text. */
class ShortcutRejectedException(val reason: ShortcutRejection) :
    IllegalArgumentException("Shortcut was not saved: ${reason::class.simpleName}")

internal object ShortcutOps {
    private const val MAX_USES = 1_000_000

    /** Drops entries that may not be stored and repairs ids and counters. */
    fun sanitize(file: ShortcutsFile): ShortcutsFile {
        val seenIds = HashSet<Long>()
        val items = file.items.asSequence()
            .map { it.copy(trigger = Shortcut.normalizeTrigger(it.trigger), uses = it.uses.coerceIn(0, MAX_USES)) }
            .filter { it.id > 0 && seenIds.add(it.id) && ShortcutPolicy.check(it.trigger, it.expansion) == null }
            .take(ShortcutPolicy.MAX_SHORTCUTS)
            .toList()
        // The highest id ever seen stays reserved, including ids of entries dropped just now.
        val highestId = file.items.maxOfOrNull { it.id } ?: 0L
        val cleaned = ShortcutsFile(
            version = SHORTCUTS_VERSION,
            nextId = maxOf(file.nextId, highestId + 1, 1L),
            items = items,
        )
        return if (cleaned == file) file else cleaned
    }

    fun recordUse(file: ShortcutsFile, id: Long): ShortcutsFile {
        if (file.items.none { it.id == id }) return file
        return file.copy(items = file.items.map { if (it.id == id) it.copy(uses = (it.uses + 1).coerceAtMost(MAX_USES)) else it })
    }

    fun delete(file: ShortcutsFile, id: Long): ShortcutsFile {
        if (file.items.none { it.id == id }) return file
        return file.copy(items = file.items.filterNot { it.id == id })
    }

    fun ShortcutEntry.toShortcut() = Shortcut(id = id, trigger = trigger, expansion = expansion, usageCount = uses)
}

/**
 * [ShortcutRepository] kept in one app-private JSON file.
 *
 * A shortcut is the user's own text, saved on purpose, so it may hold an e-mail address, a
 * phone number, a postal code, a date or a time. It cannot be named after a secret ("password",
 * "pw", "otp", "pin") or be a labelled secret ("OTP 482913"). Use [save] to learn why a
 * shortcut was refused; [upsert] throws instead.
 */
class FileShortcutRepository internal constructor(
    private val store: DataStore<ShortcutsFile>,
) : ShortcutRepository {

    override val shortcuts: Flow<List<Shortcut>> = store.data
        .catch { error ->
            if (error !is IOException) throw error
            SafeLog.w(TAG, error) { "Reading shortcuts failed; showing none" }
            emit(ShortcutsFile())
        }
        .map { file -> with(ShortcutOps) { sanitize(file).items.map { it.toShortcut() } } }
        .distinctUntilChanged()

    /**
     * Adds a shortcut (id 0) or changes the one with the same id. Saving the same trigger and
     * text twice returns the existing shortcut instead of making a copy.
     */
    suspend fun save(shortcut: Shortcut): SaveShortcutResult {
        val trigger = Shortcut.normalizeTrigger(shortcut.trigger)
        val expansion = shortcut.expansion.trim()
        ShortcutPolicy.check(trigger, expansion)?.let { return SaveShortcutResult.Rejected(it) }

        var result: SaveShortcutResult = SaveShortcutResult.Rejected(ShortcutRejection.LimitReached)
        store.updateData { stored ->
            val file = ShortcutOps.sanitize(stored)
            val existing = file.items.firstOrNull { it.id == shortcut.id && shortcut.id != 0L }
            val twin = file.items.firstOrNull { it.trigger == trigger && it.expansion == expansion }
            when {
                existing != null -> {
                    result = SaveShortcutResult.Saved(existing.id)
                    val changed = existing.copy(trigger = trigger, expansion = expansion)
                    file.copy(items = file.items.map { if (it.id == existing.id) changed else it })
                }
                twin != null -> {
                    result = SaveShortcutResult.Saved(twin.id)
                    file
                }
                file.items.size >= ShortcutPolicy.MAX_SHORTCUTS -> {
                    result = SaveShortcutResult.Rejected(ShortcutRejection.LimitReached)
                    file
                }
                else -> {
                    val id = file.nextId
                    result = SaveShortcutResult.Saved(id)
                    file.copy(nextId = id + 1, items = file.items + ShortcutEntry(id, trigger, expansion))
                }
            }
        }
        return result
    }

    /** @throws ShortcutRejectedException when the shortcut may not be stored. */
    override suspend fun upsert(shortcut: Shortcut): Long = when (val result = save(shortcut)) {
        is SaveShortcutResult.Saved -> result.id
        is SaveShortcutResult.Rejected -> throw ShortcutRejectedException(result.reason)
    }

    override suspend fun delete(id: Long) {
        store.updateData { ShortcutOps.delete(it, id) }
    }

    override suspend fun recordUse(id: Long) {
        store.updateData { ShortcutOps.recordUse(it, id) }
    }

    /** Erases every shortcut. */
    suspend fun clearAll() {
        store.updateData { it.copy(items = emptyList()) }
    }

    /** Rewrites the file without entries that may not be stored. Does nothing when it is clean. */
    suspend fun scrub() {
        store.updateData(ShortcutOps::sanitize)
    }

    private companion object {
        const val TAG = "ShortcutStorage"
    }
}
