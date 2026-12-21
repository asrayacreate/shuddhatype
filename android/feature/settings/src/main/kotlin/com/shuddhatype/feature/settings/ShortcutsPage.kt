package com.shuddhatype.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shuddhatype.core.suggest.Shortcut

@StringRes
private fun messageFor(error: ShortcutFormError): Int = when (error) {
    ShortcutFormError.EMPTY_TRIGGER -> R.string.settings_shortcut_error_empty_trigger
    ShortcutFormError.TRIGGER_HAS_SPACE -> R.string.settings_shortcut_error_space
    ShortcutFormError.TRIGGER_TOO_SHORT -> R.string.settings_shortcut_error_short_trigger
    ShortcutFormError.TRIGGER_TOO_LONG -> R.string.settings_shortcut_error_long_trigger
    ShortcutFormError.EMPTY_EXPANSION -> R.string.settings_shortcut_error_empty_text
    ShortcutFormError.EXPANSION_TOO_LONG -> R.string.settings_shortcut_error_long_text
    ShortcutFormError.SECRET -> R.string.settings_shortcut_error_secret
    ShortcutFormError.LIMIT -> R.string.settings_shortcut_error_limit
    ShortcutFormError.STORAGE -> R.string.settings_storage_failed
}

/** The number a "too short" or "too long" message mentions. */
private fun limitFor(error: ShortcutFormError): Int = when (error) {
    ShortcutFormError.TRIGGER_TOO_SHORT -> Shortcut.MIN_TRIGGER_LENGTH
    ShortcutFormError.TRIGGER_TOO_LONG -> Shortcut.MAX_TRIGGER_LENGTH
    ShortcutFormError.EXPANSION_TOO_LONG -> Shortcut.MAX_EXPANSION_LENGTH
    else -> 0
}

private fun isAboutTrigger(error: ShortcutFormError?): Boolean = when (error) {
    ShortcutFormError.EMPTY_TRIGGER,
    ShortcutFormError.TRIGGER_HAS_SPACE,
    ShortcutFormError.TRIGGER_TOO_SHORT,
    ShortcutFormError.TRIGGER_TOO_LONG,
    -> true
    else -> false
}

private fun isAboutText(error: ShortcutFormError?): Boolean = when (error) {
    ShortcutFormError.EMPTY_EXPANSION, ShortcutFormError.EXPANSION_TOO_LONG -> true
    else -> false
}

/** The user's own shortcuts: a list, and one form to add, change or delete an entry. */
@Composable
internal fun ShortcutsPage(shortcuts: List<Shortcut>, actions: SettingsActions, padding: PaddingValues, notify: (Int) -> Unit) {
    // The form survives rotation, so a long address is not lost when the phone is turned.
    var formOpen by rememberSaveable { mutableStateOf(false) }
    var editId by rememberSaveable { mutableLongStateOf(NEW_SHORTCUT) }
    var trigger by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<ShortcutFormError?>(null) }

    fun open(shortcut: Shortcut?) {
        editId = shortcut?.id ?: NEW_SHORTCUT
        trigger = shortcut?.trigger.orEmpty()
        text = shortcut?.expansion.orEmpty()
        error = null
        formOpen = true
    }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "intro") {
            Column {
                Note(stringResource(R.string.settings_shortcuts_intro))
                Button(
                    onClick = { open(null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    Text(stringResource(R.string.settings_shortcuts_add))
                }
                if (shortcuts.isEmpty()) {
                    Note(stringResource(R.string.settings_shortcuts_empty))
                    Note(stringResource(R.string.settings_shortcuts_examples))
                } else {
                    SectionTitle(stringResource(R.string.settings_shortcuts_count, shortcuts.size))
                }
            }
        }
        items(shortcuts, key = { it.id }) { shortcut ->
            ShortcutRow(shortcut, onClick = { open(shortcut) })
            RowDivider()
        }
        item(key = "end") { Spacer(Modifier.height(24.dp)) }
    }

    if (formOpen) {
        ShortcutForm(
            isNew = editId == NEW_SHORTCUT,
            trigger = trigger,
            text = text,
            error = error,
            onTrigger = {
                trigger = it
                error = null
            },
            onText = {
                text = it
                error = null
            },
            onDismiss = { formOpen = false },
            onSave = {
                actions.saveShortcut(editId, trigger.trim(), text.trim()) { problem ->
                    error = problem
                    if (problem == null) {
                        formOpen = false
                        notify(R.string.settings_shortcut_saved)
                    }
                }
            },
            onDelete = {
                formOpen = false
                actions.deleteShortcut(editId) { notify(R.string.settings_shortcut_deleted) }
            },
        )
    }
}

@Composable
private fun ShortcutRow(shortcut: Shortcut, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Text(
            text = shortcut.trigger,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = shortcut.expansion,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ShortcutForm(
    isNew: Boolean,
    trigger: String,
    text: String,
    error: ShortcutFormError?,
    onTrigger: (String) -> Unit,
    onText: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isNew) R.string.settings_shortcut_new else R.string.settings_shortcut_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = trigger,
                    onValueChange = onTrigger,
                    label = { Text(stringResource(R.string.settings_shortcut_trigger)) },
                    placeholder = { Text(stringResource(R.string.settings_shortcut_trigger_hint)) },
                    singleLine = true,
                    isError = isAboutTrigger(error),
                    // Asks the keyboard for English letters and for no correction: the name is
                    // typed as "pp", not as प्प, and stays exactly what was typed.
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Next,
                    ),
                    supportingText = when (SettingsRules.triggerNote(trigger)) {
                        TriggerNote.DEVANAGARI_KEYBOARD_ONLY -> {
                            { Text(stringResource(R.string.settings_shortcut_note_devanagari)) }
                        }
                        TriggerNote.TAP_ONLY -> {
                            { Text(stringResource(R.string.settings_shortcut_note_tap_only)) }
                        }
                        null -> null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = onText,
                    label = { Text(stringResource(R.string.settings_shortcut_text)) },
                    placeholder = { Text(stringResource(R.string.settings_shortcut_text_hint)) },
                    minLines = 3,
                    maxLines = 6,
                    isError = isAboutText(error),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(
                        text = stringResource(messageFor(error), limitFor(error)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            // Read out by TalkBack as soon as it appears.
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                Text(
                    text = stringResource(R.string.settings_shortcut_secret_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onSave) { Text(stringResource(R.string.settings_shortcut_save)) }
        },
        dismissButton = {
            Row {
                if (!isNew) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.settings_shortcut_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
            }
        },
    )
}

private const val NEW_SHORTCUT = 0L
