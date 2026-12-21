package com.shuddhatype.data.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import com.shuddhatype.core.common.DefaultDispatcherProvider
import com.shuddhatype.core.common.DispatcherProvider
import com.shuddhatype.core.common.SafeLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import java.io.File
import java.io.IOException

/** What [ShuddhaStorage.resetEverything] managed to erase. */
data class ResetResult(
    val learnedDataCleared: Boolean,
    val shortcutsCleared: Boolean,
    val templatesCleared: Boolean,
    val settingsReset: Boolean,
) {
    val complete: Boolean get() = learnedDataCleared && shortcutsCleared && templatesCleared && settingsReset
}

/**
 * Everything the keyboard keeps on the phone: settings, the personal learned-word model, the
 * user's shortcuts, the user's own letters and the recently used emoji. Small JSON files in the
 * app's private no-backup folder.
 *
 * Privacy by construction:
 * - local only: this module has no network code and asks for no permission;
 * - no cloud backup or device transfer: the files live in `noBackupFilesDir`, and the manifest
 *   of this module switches backup off as well;
 * - auto-learning never writes a code, an e-mail address or a link, and shortcuts cannot hold
 *   a password, OTP or PIN: see [PersistencePolicy] and [ShortcutPolicy];
 * - one tap erases it: [clearLearnedData] and [resetEverything].
 *
 * Use [get] in the app: there must be only one instance per process.
 */
class ShuddhaStorage private constructor(
    val settings: FileSettingsRepository,
    val personalModel: FilePersonalModelStore,
    val shortcuts: FileShortcutRepository,
    val templates: FileTemplateRepository,
    val recentEmoji: FileRecentEmojiStore,
) {

    /**
     * Erases what the keyboard picked up from use: every learned word, word pair and Roman
     * choice, and the recently used emoji. Settings, shortcuts and letters stay. Learning steps
     * that were still waiting to be written are dropped, not written afterwards.
     */
    suspend fun clearLearnedData() {
        try {
            personalModel.clearAll()
        } finally {
            recentEmoji.clear()
        }
    }

    /**
     * One tap, everything gone: learned data, shortcuts and the user's own letters are erased
     * and settings return to their defaults. Every part is attempted even when another fails.
     */
    suspend fun resetEverything(keepOnboarding: Boolean = true): ResetResult = ResetResult(
        learnedDataCleared = attempt("learned data") { clearLearnedData() },
        shortcutsCleared = attempt("shortcuts") { shortcuts.clearAll() },
        templatesCleared = attempt("letters") { templates.clearAll() },
        settingsReset = attempt("settings") { settings.resetToDefaults(keepOnboarding) },
    )

    private suspend fun attempt(what: String, block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: IOException) {
        SafeLog.w(TAG, e) { "Erasing $what failed" }
        false
    }

    companion object {
        private const val TAG = "ShuddhaStorage"
        private const val DIRECTORY = "shuddhatype"
        internal const val SETTINGS_FILE = "settings.json"
        internal const val PERSONAL_MODEL_FILE = "personal_model.json"
        internal const val SHORTCUTS_FILE = "shortcuts.json"
        internal const val TEMPLATES_FILE = "templates.json"
        internal const val EMOJI_FILE = "emoji.json"

        @Volatile
        private var instance: ShuddhaStorage? = null

        /** The one storage of this process. Cheap to call; files are opened on first use. */
        fun get(context: Context, dispatchers: DispatcherProvider = DefaultDispatcherProvider): ShuddhaStorage =
            instance ?: synchronized(this) {
                instance ?: create(
                    directory = File(context.applicationContext.noBackupFilesDir, DIRECTORY),
                    scope = CoroutineScope(SupervisorJob() + dispatchers.io),
                ).also { instance = it }
            }

        /**
         * Opens the storage in [directory]. File reads and writes run in [scope], which must use
         * an I/O dispatcher; cancelling it closes the files. Only one storage may be open per
         * directory at a time.
         */
        fun create(
            directory: File,
            scope: CoroutineScope,
            clock: () -> Long = System::currentTimeMillis,
            limits: PersonalModelLimits = PersonalModelLimits(),
        ): ShuddhaStorage {
            val storage = ShuddhaStorage(
                settings = FileSettingsRepository(
                    open(File(directory, SETTINGS_FILE), SettingsFile.serializer(), SettingsFile(), scope),
                ),
                personalModel = FilePersonalModelStore(
                    open(File(directory, PERSONAL_MODEL_FILE), PersonalModelFile.serializer(), PersonalModelFile(), scope),
                    clock,
                    limits,
                ),
                shortcuts = FileShortcutRepository(
                    open(File(directory, SHORTCUTS_FILE), ShortcutsFile.serializer(), ShortcutsFile(), scope),
                ),
                templates = FileTemplateRepository(
                    open(File(directory, TEMPLATES_FILE), TemplatesFile.serializer(), TemplatesFile(), scope),
                ),
                recentEmoji = FileRecentEmojiStore(
                    open(File(directory, EMOJI_FILE), EmojiFile.serializer(), EmojiFile(), scope),
                ),
            )
            // The personal model is cleaned by load(); the shortcut and letter files are cleaned here.
            scope.launch {
                try {
                    storage.shortcuts.scrub()
                    storage.templates.scrub()
                } catch (e: IOException) {
                    SafeLog.w(TAG, e) { "Cleaning the shortcut and letter files failed" }
                }
            }
            return storage
        }

        private fun <T> open(file: File, serializer: KSerializer<T>, default: T, scope: CoroutineScope): DataStore<T> =
            DataStoreFactory.create(
                serializer = JsonFileSerializer(serializer, default),
                corruptionHandler = ReplaceFileCorruptionHandler {
                    SafeLog.w(TAG) { "${file.name} was unreadable and has been reset" }
                    default
                },
                scope = scope,
                produceFile = { file },
            )
    }
}
