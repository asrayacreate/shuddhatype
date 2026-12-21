package com.shuddhatype.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

/** The first screen: two set-up steps, then a place to try the keyboard. */
@Composable
internal fun SetupScreen(step: SetupStep, onEnable: () -> Unit, onSelect: () -> Unit, onSettings: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    // Readable on tablets and in landscape: the column does not stretch edge to edge.
                    .widthIn(max = 560.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val ready = step == SetupStep.DONE
                Text(
                    text = stringResource(if (ready) R.string.setup_ready_title else R.string.setup_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() },
                )
                if (!ready) {
                    Text(
                        text = stringResource(R.string.setup_intro),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                StepCard(
                    number = 1,
                    title = stringResource(R.string.setup_step_enable_title),
                    text = stringResource(R.string.setup_step_enable_text),
                    button = stringResource(R.string.setup_step_enable_button),
                    state = if (step == SetupStep.ENABLE) StepState.CURRENT else StepState.DONE,
                    onClick = onEnable,
                )
                StepCard(
                    number = 2,
                    title = stringResource(R.string.setup_step_select_title),
                    text = stringResource(R.string.setup_step_select_text),
                    button = stringResource(R.string.setup_step_select_button),
                    state = when (step) {
                        SetupStep.ENABLE -> StepState.WAITING
                        SetupStep.SELECT -> StepState.CURRENT
                        SetupStep.DONE -> StepState.DONE
                    },
                    onClick = onSelect,
                )

                if (ready) TryCard()

                OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(stringResource(R.string.setup_open_settings), style = MaterialTheme.typography.labelLarge)
                        Text(stringResource(R.string.setup_settings_summary), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

private enum class StepState { WAITING, CURRENT, DONE }

@Composable
private fun StepCard(number: Int, title: String, text: String, button: String, state: StepState, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val done = stringResource(R.string.setup_step_done)
    val stepLabel = stringResource(R.string.setup_step_number, number)
    Surface(
        color = if (state == StepState.CURRENT) colors.primaryContainer else colors.surfaceContainer,
        contentColor = if (state == StepState.CURRENT) colors.onPrimaryContainer else colors.onSurface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The numbered badge turns into a tick when the step is finished.
                Surface(
                    color = if (state == StepState.DONE) colors.primary else colors.surface,
                    contentColor = if (state == StepState.DONE) colors.onPrimary else colors.onSurface,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(36.dp)
                        .clearAndSetSemantics { },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (state == StepState.DONE) "✓" else number.toString(),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            heading()
                            contentDescription = "$stepLabel. $title"
                            if (state == StepState.DONE) stateDescription = done
                        },
                )
            }
            if (state == StepState.CURRENT) {
                Spacer(Modifier.height(12.dp))
                Text(text, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(button) }
            }
        }
    }
}

@Composable
private fun TryCard() {
    // Only a place to try the keys: the app never stores or reads what is typed here.
    var sample by rememberSaveable { mutableStateOf("") }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.setup_ready_text),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = sample,
                onValueChange = { sample = it },
                label = { Text(stringResource(R.string.setup_try_label)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
