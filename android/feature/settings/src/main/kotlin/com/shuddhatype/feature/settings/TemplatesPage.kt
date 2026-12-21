package com.shuddhatype.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.shuddhatype.core.nepali.LetterTemplates
import com.shuddhatype.data.storage.SavedTemplate

@StringRes
private fun messageFor(error: TemplateFormError): Int = when (error) {
    TemplateFormError.NAME_TOO_SHORT -> R.string.settings_template_error_short_name
    TemplateFormError.NAME_TOO_LONG -> R.string.settings_template_error_long_name
    TemplateFormError.NAME_HAS_LINE_BREAK -> R.string.settings_template_error_name_line
    TemplateFormError.BODY_EMPTY -> R.string.settings_template_error_empty_body
    TemplateFormError.BODY_TOO_LONG -> R.string.settings_template_error_long_body
    TemplateFormError.SECRET -> R.string.settings_template_error_secret
    TemplateFormError.LIMIT -> R.string.settings_template_error_limit
    TemplateFormError.STORAGE -> R.string.settings_storage_failed
}

/** The number a "too short" or "too long" message mentions. */
private fun limitFor(error: TemplateFormError): Int = when (error) {
    TemplateFormError.NAME_TOO_SHORT -> LetterTemplates.MIN_NAME
    TemplateFormError.NAME_TOO_LONG -> LetterTemplates.MAX_NAME
    TemplateFormError.BODY_TOO_LONG -> LetterTemplates.MAX_BODY
    else -> 0
}

private fun isAboutName(error: TemplateFormError?): Boolean = when (error) {
    TemplateFormError.NAME_TOO_SHORT, TemplateFormError.NAME_TOO_LONG, TemplateFormError.NAME_HAS_LINE_BREAK -> true
    else -> false
}

private fun isAboutBody(error: TemplateFormError?): Boolean = when (error) {
    TemplateFormError.BODY_EMPTY, TemplateFormError.BODY_TOO_LONG -> true
    else -> false
}

/**
 * Formal letters. The five ready ones can be filled in here and copied; the user's own can be
 * added, changed and deleted. The keyboard's ढाँचा key offers all of them by name.
 */
@Composable
internal fun TemplatesPage(templates: List<SavedTemplate>, actions: SettingsActions, padding: PaddingValues, notify: (Int) -> Unit) {
    // Both forms survive rotation, so a half-filled letter is not lost when the phone is turned.
    var formOpen by rememberSaveable { mutableStateOf(false) }
    var editId by rememberSaveable { mutableLongStateOf(NEW_TEMPLATE) }
    var name by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<TemplateFormError?>(null) }

    var fillOpen by rememberSaveable { mutableStateOf(false) }
    var fillName by rememberSaveable { mutableStateOf("") }
    var fillText by rememberSaveable { mutableStateOf("") }

    val context = LocalContext.current
    val clipLabel = stringResource(R.string.settings_template_clip_label)
    val ownNames = remember(templates) { templates.mapTo(HashSet()) { it.name } }

    fun openForm(id: Long, letterName: String, letterBody: String) {
        editId = id
        name = letterName
        body = letterBody
        error = null
        formOpen = true
    }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "intro") {
            Column {
                Note(stringResource(R.string.settings_templates_intro))
                SectionTitle(stringResource(R.string.settings_templates_section_ready))
                Note(stringResource(R.string.settings_templates_ready_note))
            }
        }
        items(LetterTemplates.BUILT_IN, key = { "ready:" + it.name }) { letter ->
            val replaced = letter.name in ownNames
            LetterRow(
                name = letter.name,
                summary = if (replaced) stringResource(R.string.settings_templates_replaced) else SettingsRules.firstLine(letter.body),
                onClick = {
                    fillName = letter.name
                    fillText = letter.body
                    fillOpen = true
                },
            )
            RowDivider()
        }
        item(key = "own") {
            Column {
                SectionTitle(stringResource(R.string.settings_templates_section_own))
                Button(
                    onClick = { openForm(NEW_TEMPLATE, "", "") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    Text(stringResource(R.string.settings_templates_add))
                }
                if (templates.isEmpty()) {
                    Note(stringResource(R.string.settings_templates_empty))
                } else {
                    Note(stringResource(R.string.settings_templates_count, templates.size))
                }
            }
        }
        items(templates, key = { it.id }) { letter ->
            LetterRow(
                name = letter.name,
                summary = SettingsRules.firstLine(letter.body),
                onClick = { openForm(letter.id, letter.name, letter.body) },
            )
            RowDivider()
        }
        item(key = "end") { Spacer(Modifier.height(24.dp)) }
    }

    if (fillOpen) {
        FillDialog(
            name = fillName,
            text = fillText,
            onText = { fillText = it },
            onCopy = {
                // The platform clipboard: nothing leaves the phone, and no permission is needed.
                val copied = runCatching {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard.setPrimaryClip(ClipData.newPlainText(clipLabel, fillText))
                }.isSuccess
                if (copied) fillOpen = false
                notify(if (copied) R.string.settings_template_copied else R.string.settings_template_copy_failed)
            },
            onMakeOwn = {
                fillOpen = false
                // A letter of the user's with this name already? Then this changes that one.
                val existing = templates.firstOrNull { it.name == fillName }
                openForm(existing?.id ?: NEW_TEMPLATE, fillName, fillText)
            },
            onDismiss = { fillOpen = false },
        )
    }

    if (formOpen) {
        TemplateForm(
            isNew = editId == NEW_TEMPLATE,
            name = name,
            body = body,
            error = error,
            onName = {
                name = it
                error = null
            },
            onBody = {
                body = it
                error = null
            },
            onDismiss = { formOpen = false },
            onSave = {
                actions.saveTemplate(editId, name, body) { problem ->
                    error = problem
                    if (problem == null) {
                        formOpen = false
                        notify(R.string.settings_template_saved)
                    }
                }
            },
            onDelete = {
                formOpen = false
                actions.deleteTemplate(editId) { notify(R.string.settings_template_deleted) }
            },
        )
    }
}

@Composable
private fun LetterRow(name: String, summary: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (summary.isNotEmpty()) {
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A ready letter in a box that can be typed in: fill the blanks, then copy the whole of it. */
@Composable
private fun FillDialog(
    name: String,
    text: String,
    onText: (String) -> Unit,
    onCopy: () -> Unit,
    onMakeOwn: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        // A tap beside the box must not throw away a letter that is half filled in.
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.settings_template_fill_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = onText,
                    minLines = LETTER_MIN_LINES,
                    maxLines = LETTER_MAX_LINES,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.settings_template_blanks_left, LetterTemplates.blanks(text).size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                OutlinedButton(
                    onClick = onMakeOwn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                ) {
                    Text(stringResource(R.string.settings_template_make_own))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCopy) { Text(stringResource(R.string.settings_template_copy)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_template_close)) }
        },
    )
}

@Composable
private fun TemplateForm(
    isNew: Boolean,
    name: String,
    body: String,
    error: TemplateFormError?,
    onName: (String) -> Unit,
    onBody: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(if (isNew) R.string.settings_template_new else R.string.settings_template_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = onName,
                    label = { Text(stringResource(R.string.settings_template_name)) },
                    placeholder = { Text(stringResource(R.string.settings_template_name_hint)) },
                    singleLine = true,
                    isError = isAboutName(error),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = body,
                    onValueChange = onBody,
                    label = { Text(stringResource(R.string.settings_template_body)) },
                    placeholder = { Text(stringResource(R.string.settings_template_body_hint)) },
                    minLines = LETTER_MIN_LINES,
                    maxLines = LETTER_MAX_LINES,
                    isError = isAboutBody(error),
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
                    text = stringResource(R.string.settings_template_form_note),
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

private const val NEW_TEMPLATE = 0L
private const val LETTER_MIN_LINES = 6
private const val LETTER_MAX_LINES = 12
