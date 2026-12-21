package com.shuddhatype.data.storage

import androidx.datastore.core.DataStore
import com.shuddhatype.core.common.SafeLog
import com.shuddhatype.core.nepali.LetterTemplates
import com.shuddhatype.core.nepali.TemplateProblem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import java.io.IOException

@Serializable
internal data class TemplateEntry(
    val id: Long,
    val name: String,
    val body: String,
)

@Serializable
internal data class TemplatesFile(
    val version: Int = TEMPLATES_VERSION,
    /** Ids are never reused, even after a delete, so an old id cannot point at a new letter. */
    val nextId: Long = 1,
    val items: List<TemplateEntry> = emptyList(),
)

internal const val TEMPLATES_VERSION = 1

/** A letter the user wrote and saved, with its blanks in square brackets. */
data class SavedTemplate(val id: Long, val name: String, val body: String)

/** Why a letter was not saved. Shown to the user by the settings screen. */
sealed interface TemplateRejection {
    data class Invalid(val problem: TemplateProblem) : TemplateRejection

    /** The letter is named after a secret ("password", "otp", "pin") or holds a labelled one. */
    data object SensitiveContent : TemplateRejection

    /** The user already has the maximum number of letters. */
    data object LimitReached : TemplateRejection
}

sealed interface SaveTemplateResult {
    data class Saved(val id: Long) : SaveTemplateResult
    data class Rejected(val reason: TemplateRejection) : SaveTemplateResult
}

internal object TemplatePolicy {
    const val MAX_TEMPLATES = 100

    /**
     * Null when the letter may be stored. A letter is text the user saves on purpose, so names,
     * addresses and phone numbers are fine. Like a shortcut it cannot be a place to keep a
     * password: a letter called "password" or holding "password: …" is refused. A letter that
     * is merely about a password ("पासवर्ड रिसेट निवेदन") is an ordinary letter.
     */
    fun check(name: String, body: String): TemplateRejection? {
        LetterTemplates.check(name, body)?.let { return TemplateRejection.Invalid(it) }
        val sensitive = PersistencePolicy.isSecretName(name) || PersistencePolicy.holdsLabelledValue(body)
        return if (sensitive) TemplateRejection.SensitiveContent else null
    }

    fun cleanName(name: String): String = name.trim()

    /** Line ends are stored the Unix way, so a letter pasted from a computer has no stray marks. */
    fun cleanBody(body: String): String = body.replace("\r\n", "\n").replace('\r', '\n').trim()
}

internal object TemplateOps {

    /** Drops entries that may not be stored and repairs ids. One letter per name: the first stays. */
    fun sanitize(file: TemplatesFile): TemplatesFile {
        val seenIds = HashSet<Long>()
        val seenNames = HashSet<String>()
        val items = file.items.asSequence()
            .map { it.copy(name = TemplatePolicy.cleanName(it.name), body = TemplatePolicy.cleanBody(it.body)) }
            .filter { it.id > 0 && TemplatePolicy.check(it.name, it.body) == null && seenIds.add(it.id) && seenNames.add(it.name) }
            .take(TemplatePolicy.MAX_TEMPLATES)
            .toList()
        val highestId = file.items.maxOfOrNull { it.id } ?: 0L
        val cleaned = TemplatesFile(
            version = TEMPLATES_VERSION,
            nextId = maxOf(file.nextId, highestId + 1, 1L),
            items = items,
        )
        return if (cleaned == file) file else cleaned
    }

    fun delete(file: TemplatesFile, id: Long): TemplatesFile {
        if (file.items.none { it.id == id }) return file
        return file.copy(items = file.items.filterNot { it.id == id })
    }

    fun TemplateEntry.toTemplate() = SavedTemplate(id = id, name = name, body = body)
}

/**
 * The user's own letters, kept in one app-private JSON file. Local only, like everything else
 * the keyboard stores; erased by "reset everything".
 */
class FileTemplateRepository internal constructor(
    private val store: DataStore<TemplatesFile>,
) {

    /** The saved letters in the order they were added. If the file cannot be read, none. */
    val templates: Flow<List<SavedTemplate>> = store.data
        .catch { error ->
            if (error !is IOException) throw error
            SafeLog.w(TAG, error) { "Reading letters failed; showing none" }
            emit(TemplatesFile())
        }
        .map { file -> with(TemplateOps) { sanitize(file).items.map { it.toTemplate() } } }
        .distinctUntilChanged()

    /**
     * Adds a letter ([id] 0) or changes the one with that id. The name is what the user picks a
     * letter by, so there is one letter per name: saving under a name that is already taken
     * replaces that letter and keeps its place in the list.
     */
    suspend fun save(id: Long, name: String, body: String): SaveTemplateResult {
        val cleanName = TemplatePolicy.cleanName(name)
        val cleanBody = TemplatePolicy.cleanBody(body)
        TemplatePolicy.check(cleanName, cleanBody)?.let { return SaveTemplateResult.Rejected(it) }

        var result: SaveTemplateResult = SaveTemplateResult.Rejected(TemplateRejection.LimitReached)
        store.updateData { stored ->
            val file = TemplateOps.sanitize(stored)
            val edited = file.items.firstOrNull { it.id == id && id != 0L }
            val sameName = file.items.firstOrNull { it.name == cleanName }
            // The letter that ends up holding this name; the edited one wins over its namesake.
            val target = edited ?: sameName
            when {
                target != null -> {
                    result = SaveTemplateResult.Saved(target.id)
                    val changed = target.copy(name = cleanName, body = cleanBody)
                    val others = file.items.filterNot { it.id != target.id && it.name == cleanName }
                    file.copy(items = others.map { if (it.id == target.id) changed else it })
                }
                file.items.size >= TemplatePolicy.MAX_TEMPLATES -> {
                    result = SaveTemplateResult.Rejected(TemplateRejection.LimitReached)
                    file
                }
                else -> {
                    val newId = file.nextId
                    result = SaveTemplateResult.Saved(newId)
                    file.copy(nextId = newId + 1, items = file.items + TemplateEntry(newId, cleanName, cleanBody))
                }
            }
        }
        return result
    }

    suspend fun delete(id: Long) {
        store.updateData { TemplateOps.delete(it, id) }
    }

    /** Erases every saved letter. */
    suspend fun clearAll() {
        store.updateData { it.copy(items = emptyList()) }
    }

    /** Rewrites the file without entries that may not be stored. Does nothing when it is clean. */
    suspend fun scrub() {
        store.updateData(TemplateOps::sanitize)
    }

    private companion object {
        const val TAG = "TemplateStorage"
    }
}
