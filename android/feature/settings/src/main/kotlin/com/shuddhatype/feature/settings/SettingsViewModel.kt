package com.shuddhatype.feature.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.SafeLog
import com.shuddhatype.core.suggest.Shortcut
import com.shuddhatype.data.storage.SavedTemplate
import com.shuddhatype.data.storage.ShuddhaStorage
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the screen shows. */
data class SettingsUiState(
    val settings: KeyboardSettings,
    val shortcuts: List<Shortcut>,
    val learnedWords: Int,
    val templates: List<SavedTemplate> = emptyList(),
)

/** What the screen can ask for. Results come back on the main thread. */
interface SettingsActions {
    fun update(transform: (KeyboardSettings) -> KeyboardSettings)

    /** [onResult] gets null when the shortcut was saved, otherwise why it was refused. */
    fun saveShortcut(id: Long, trigger: String, expansion: String, onResult: (ShortcutFormError?) -> Unit)

    fun deleteShortcut(id: Long, onDone: () -> Unit)

    /** [onResult] gets null when the letter was saved, otherwise why it was refused. */
    fun saveTemplate(id: Long, name: String, body: String, onResult: (TemplateFormError?) -> Unit)

    fun deleteTemplate(id: Long, onDone: () -> Unit)

    /** [onDone] gets false when the phone could not write the change. */
    fun clearLearnedData(onDone: (Boolean) -> Unit)

    fun resetEverything(onDone: (Boolean) -> Unit)
}

/**
 * Keeps the screen's work alive across rotation: a tap on "clear" still finishes if the screen
 * is rebuilt halfway through.
 */
class SettingsViewModel(application: Application) : AndroidViewModel(application), SettingsActions {
    private val controller = SettingsController(ShuddhaStorage.get(application))

    /** Null until the saved settings have been read. */
    val state: StateFlow<SettingsUiState?> =
        combine(
            controller.settings,
            controller.shortcuts,
            controller.learnedWords,
            controller.templates,
        ) { settings, shortcuts, learned, templates ->
            SettingsUiState(settings, shortcuts, learned, templates)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** What the Preeti page holds. In memory only: it goes when the settings screen is left. */
    val converter = ConverterState(viewModelScope, Dispatchers.Default)

    override fun update(transform: (KeyboardSettings) -> KeyboardSettings) {
        viewModelScope.launch { writing("settings") { controller.update(transform) } }
    }

    override fun saveShortcut(id: Long, trigger: String, expansion: String, onResult: (ShortcutFormError?) -> Unit) {
        viewModelScope.launch {
            var error: ShortcutFormError? = null
            val written = writing("shortcut") { error = controller.saveShortcut(id, trigger, expansion) }
            onResult(if (written) error else ShortcutFormError.STORAGE)
        }
    }

    override fun deleteShortcut(id: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            writing("shortcut") { controller.deleteShortcut(id) }
            onDone()
        }
    }

    override fun saveTemplate(id: Long, name: String, body: String, onResult: (TemplateFormError?) -> Unit) {
        viewModelScope.launch {
            var error: TemplateFormError? = null
            val written = writing("letter") { error = controller.saveTemplate(id, name, body) }
            onResult(if (written) error else TemplateFormError.STORAGE)
        }
    }

    override fun deleteTemplate(id: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            writing("letter") { controller.deleteTemplate(id) }
            onDone()
        }
    }

    override fun clearLearnedData(onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(writing("learned data") { controller.clearLearnedData() }) }
    }

    override fun resetEverything(onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            var complete = false
            val written = writing("reset") {
                val result = controller.resetEverything()
                complete = result.complete
            }
            onDone(written && complete)
        }
    }

    /** A full disk must not crash the settings screen. Never logs what was being written. */
    private suspend fun writing(what: String, block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: IOException) {
        SafeLog.w(TAG, e) { "Could not write $what" }
        false
    }

    private companion object {
        const val TAG = "SettingsViewModel"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
