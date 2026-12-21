package com.shuddhatype.data.storage

import androidx.datastore.core.DataStore
import com.shuddhatype.core.common.SafeLog
import com.shuddhatype.core.common.TextClassifier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import java.io.IOException

@Serializable
internal data class EmojiFile(
    val version: Int = EMOJI_VERSION,
    /** Newest first. */
    val recent: List<String> = emptyList(),
)

internal const val EMOJI_VERSION = 1

internal object EmojiPolicy {
    /** Two rows of the emoji pad: the handful a person really reuses. */
    const val MAX_RECENT = 16

    /** A family or a flag is a short chain of joined pictures; anything longer is not one emoji. */
    const val MAX_LENGTH = 24

    /**
     * The check at the storage door. This file is fed by taps on the emoji pad; only a picture
     * gets in, so whatever goes wrong elsewhere it cannot come to hold something a person typed.
     */
    fun accepts(emoji: String): Boolean = emoji.length <= MAX_LENGTH && TextClassifier.isEmoji(emoji)
}

internal object EmojiOps {

    /** [emoji] moves to the front; each emoji is listed once. */
    fun remember(file: EmojiFile, emoji: String): EmojiFile {
        if (file.recent.firstOrNull() == emoji) return file
        return file.copy(recent = (listOf(emoji) + file.recent.filterNot { it == emoji }).take(EmojiPolicy.MAX_RECENT))
    }

    /** Drops anything that is not an emoji (a file edited by hand) and applies the limit. */
    fun sanitize(file: EmojiFile): EmojiFile {
        val cleaned = EmojiFile(
            version = EMOJI_VERSION,
            recent = file.recent.filter(EmojiPolicy::accepts).distinct().take(EmojiPolicy.MAX_RECENT),
        )
        return if (cleaned == file) file else cleaned
    }
}

/**
 * The emoji the user picked most recently, newest first, in one app-private JSON file. Local
 * only, like everything else the keyboard stores; erased together with the learned words.
 */
class FileRecentEmojiStore internal constructor(
    private val store: DataStore<EmojiFile>,
) {

    /** If the file cannot be read, none. */
    val recent: Flow<List<String>> = store.data
        .catch { error ->
            if (error !is IOException) throw error
            SafeLog.w(TAG, error) { "Reading recent emoji failed; showing none" }
            emit(EmojiFile())
        }
        .map { EmojiOps.sanitize(it).recent }
        .distinctUntilChanged()

    /** Puts [emoji] first. Anything that is not an emoji is ignored. */
    suspend fun recordUse(emoji: String) {
        if (!EmojiPolicy.accepts(emoji)) return
        store.updateData { EmojiOps.remember(EmojiOps.sanitize(it), emoji) }
    }

    suspend fun clear() {
        store.updateData { if (it.recent.isEmpty()) it else it.copy(recent = emptyList()) }
    }

    private companion object {
        const val TAG = "EmojiStorage"
    }
}
