package com.shuddhatype.feature.settings

import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.suggest.Shortcut
import com.shuddhatype.data.storage.ResetResult
import com.shuddhatype.data.storage.SavedTemplate
import com.shuddhatype.data.storage.ShuddhaStorage
import kotlinx.coroutines.flow.Flow

/**
 * Everything the settings screen can read or change. All of it is the app's own local storage:
 * there is no account, no sync and no network call behind any of these.
 */
class SettingsController(private val storage: ShuddhaStorage) {
    val settings: Flow<KeyboardSettings> = storage.settings.settings
    val shortcuts: Flow<List<Shortcut>> = storage.shortcuts.shortcuts

    /** The letters the user wrote. The five built-in ones are not stored; they are always there. */
    val templates: Flow<List<SavedTemplate>> = storage.templates.templates

    /** How many words the keyboard has learned from the user's typing. */
    val learnedWords: Flow<Int> = storage.personalModel.learnedWordCount

    suspend fun update(transform: (KeyboardSettings) -> KeyboardSettings) = storage.settings.update(transform)

    /**
     * Saves a new shortcut ([id] 0) or changes an existing one.
     * @return null when saved, otherwise the reason it was refused
     */
    suspend fun saveShortcut(id: Long, trigger: String, expansion: String): ShortcutFormError? {
        SettingsRules.checkShortcut(trigger, expansion)?.let { return it }
        return SettingsRules.errorOf(storage.shortcuts.save(Shortcut(id = id, trigger = trigger, expansion = expansion)))
    }

    suspend fun deleteShortcut(id: Long) = storage.shortcuts.delete(id)

    /**
     * Saves a new letter ([id] 0) or changes an existing one. A letter saved under the name of
     * another takes that letter's place.
     * @return null when saved, otherwise the reason it was refused
     */
    suspend fun saveTemplate(id: Long, name: String, body: String): TemplateFormError? {
        SettingsRules.checkTemplate(name, body)?.let { return it }
        return SettingsRules.errorOf(storage.templates.save(id, name, body))
    }

    suspend fun deleteTemplate(id: Long) = storage.templates.delete(id)

    /** Forgets every learned word and word pair. Settings and shortcuts stay. */
    suspend fun clearLearnedData() = storage.clearLearnedData()

    /** Forgets learned words, deletes all shortcuts and letters, and puts every setting back to its default. */
    suspend fun resetEverything(): ResetResult = storage.resetEverything(keepOnboarding = true)
}
