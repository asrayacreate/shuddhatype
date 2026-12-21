package com.shuddhatype.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@StringRes
private fun messageFor(problem: ConvertProblem): Int = when (problem) {
    ConvertProblem.EMPTY -> R.string.settings_converter_error_empty
    ConvertProblem.ALREADY_UNICODE -> R.string.settings_converter_error_already_unicode
    ConvertProblem.NOT_PREETI -> R.string.settings_converter_error_not_preeti
    ConvertProblem.NO_DEVANAGARI -> R.string.settings_converter_error_no_devanagari
    ConvertProblem.TOO_LONG -> R.string.settings_converter_error_too_long
    ConvertProblem.NOTHING_TO_PASTE -> R.string.settings_converter_error_nothing_to_paste
    ConvertProblem.NOTHING_TO_COPY -> R.string.settings_converter_error_nothing_to_copy
    ConvertProblem.FAILED -> R.string.settings_converter_error_failed
}

@StringRes
private fun nameOf(way: ConvertDirection): Int = when (way) {
    ConvertDirection.TO_UNICODE -> R.string.settings_converter_to_unicode
    ConvertDirection.TO_PREETI -> R.string.settings_converter_to_preeti
}

/** The arrow in the name is drawn, not read: a screen reader gets these words instead. */
@StringRes
private fun spokenNameOf(way: ConvertDirection): Int = when (way) {
    ConvertDirection.TO_UNICODE -> R.string.settings_converter_to_unicode_spoken
    ConvertDirection.TO_PREETI -> R.string.settings_converter_to_preeti_spoken
}

/**
 * Preeti text is made of Latin letters and signs that only look Nepali in its font. A keyboard
 * must not capitalise or correct them: every key has to stay exactly what it is.
 */
private val AS_TYPED = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false)

/**
 * Old Preeti text into Unicode, and Unicode into Preeti: paste, convert, copy.
 *
 * All of it happens on the phone. The clipboard is read only when the paste button is tapped
 * and written only when the copy button is, and [converter] keeps the text in memory alone.
 */
@Composable
internal fun ConverterPage(converter: ConverterState, padding: PaddingValues, notify: (Int) -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val clipLabel = stringResource(R.string.settings_converter_clip_label)
    val toUnicode = converter.direction == ConvertDirection.TO_UNICODE
    val problem = converter.problem

    // A new result is scrolled into view: on a small phone its box starts below the screen's edge.
    val resultBox = remember { BringIntoViewRequester() }
    var resultsShown by remember { mutableIntStateOf(converter.results) }
    LaunchedEffect(converter.results) {
        if (converter.results != resultsShown) {
            resultsShown = converter.results
            resultBox.bringIntoView()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding),
    ) {
        Note(stringResource(R.string.settings_converter_intro))
        DirectionButtons(converter.direction, converter::choose)
        Note(
            stringResource(
                if (toUnicode) R.string.settings_converter_to_unicode_note else R.string.settings_converter_to_preeti_note,
            ),
        )

        OutlinedTextField(
            value = converter.input,
            onValueChange = converter::editInput,
            label = {
                Text(stringResource(if (toUnicode) R.string.settings_converter_preeti_text else R.string.settings_converter_unicode_text))
            },
            placeholder = {
                Text(stringResource(if (toUnicode) R.string.settings_converter_paste_preeti else R.string.settings_converter_paste_unicode))
            },
            minLines = BOX_MIN_LINES,
            maxLines = INPUT_MAX_LINES,
            keyboardOptions = if (toUnicode) AS_TYPED else KeyboardOptions.Default,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = { converter.paste(clipboardText(context)) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_converter_paste))
            }
            OutlinedButton(
                onClick = converter::clear,
                enabled = converter.input.isNotEmpty() || converter.output.isNotEmpty(),
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.settings_converter_clear))
            }
        }
        Button(
            onClick = {
                // Puts the keyboard away, so that the result is not hidden behind it.
                focus.clearFocus()
                converter.convert()
            },
            enabled = !converter.working,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(stringResource(if (converter.working) R.string.settings_converter_working else R.string.settings_converter_convert))
        }
        if (problem != null) {
            Text(
                text = stringResource(messageFor(problem), ConverterRules.MAX_INPUT),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    // Read out by TalkBack as soon as it appears.
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        Column(Modifier.bringIntoViewRequester(resultBox)) {
            // Can be typed in: a word the conversion got wrong is put right before copying.
            OutlinedTextField(
                value = converter.output,
                onValueChange = converter::editOutput,
                label = {
                    Text(stringResource(if (toUnicode) R.string.settings_converter_unicode_text else R.string.settings_converter_preeti_text))
                },
                placeholder = { Text(stringResource(R.string.settings_converter_result_hint)) },
                minLines = BOX_MIN_LINES,
                maxLines = OUTPUT_MAX_LINES,
                keyboardOptions = if (toUnicode) KeyboardOptions.Default else AS_TYPED,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            )
            if (converter.outOfDate) {
                Note(stringResource(R.string.settings_converter_out_of_date))
            }
            if (converter.lacking.isNotEmpty() && converter.output.isNotEmpty()) {
                Note(stringResource(R.string.settings_converter_lacking, ConverterRules.spaced(converter.lacking)))
            }
            Button(
                onClick = {
                    val text = converter.textToCopy()
                    if (text != null) {
                        val copied = copyToClipboard(context, clipLabel, text)
                        notify(if (copied) R.string.settings_template_copied else R.string.settings_template_copy_failed)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(stringResource(R.string.settings_converter_copy))
            }
        }
        Note(stringResource(R.string.settings_converter_privacy))
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun DirectionButtons(selected: ConvertDirection, onSelect: (ConvertDirection) -> Unit) {
    val ways = ConvertDirection.entries
    SingleChoiceSegmentedButtonRow(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        ways.forEachIndexed { index, way ->
            val spoken = stringResource(spokenNameOf(way))
            SegmentedButton(
                selected = selected == way,
                onClick = { onSelect(way) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = ways.size),
                // No tick: the chosen button is filled, and the two names need the room.
                icon = {},
            ) {
                Text(
                    text = stringResource(nameOf(way)),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
                )
            }
        }
    }
}

/**
 * The text on the clipboard, or null for a picture, a file or nothing at all. Called only from
 * the paste button: Android then shows its own notice that the clipboard was read.
 */
private fun clipboardText(context: Context): String? = runCatching {
    val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
    if (clip != null && clip.itemCount > 0) clip.getItemAt(0).text?.toString() else null
}.getOrNull()

/** The platform clipboard: nothing leaves the phone, and no permission is needed. */
private fun copyToClipboard(context: Context, label: String, text: String): Boolean = runCatching {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
}.isSuccess

private const val BOX_MIN_LINES = 4
private const val INPUT_MAX_LINES = 8
private const val OUTPUT_MAX_LINES = 10
