package com.shuddhatype.feature.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shuddhatype.core.common.AppearanceSettings
import com.shuddhatype.core.common.HapticStrength
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.ThemeMode
import com.shuddhatype.core.nepali.LetterTemplates
import com.shuddhatype.core.nepali.ThirdPartyNotices
import kotlinx.coroutines.launch

/** The pages of the settings screen. HOME lists the others. */
enum class SettingsPage(@StringRes val title: Int) {
    HOME(R.string.settings_title),
    LANGUAGES(R.string.settings_home_languages),
    TYPING(R.string.settings_home_typing),
    APPEARANCE(R.string.settings_home_appearance),
    FEEDBACK(R.string.settings_home_feedback),
    VOICE(R.string.settings_home_voice),
    SHORTCUTS(R.string.settings_home_shortcuts),
    TEMPLATES(R.string.settings_home_templates),
    CONVERTER(R.string.settings_home_converter),
    PRIVACY(R.string.settings_home_privacy),
    ABOUT(R.string.settings_home_about),
}

/**
 * The whole settings screen.
 *
 * @param state null while the saved settings are still being read
 * @param converter what the Preeti page holds; kept by the caller so that it survives rotation
 * @param startPage the page to open on; the keyboard opens SHORTCUTS directly
 * @param onClose leaves the screen
 */
@Composable
fun SettingsApp(
    state: SettingsUiState?,
    actions: SettingsActions,
    converter: ConverterState,
    startPage: SettingsPage,
    onClose: () -> Unit,
) {
    var page by rememberSaveable(startPage) { mutableStateOf(startPage) }
    val snackbars = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // Resources, not the context: these follow a language change while the screen is open.
    val resources = LocalResources.current
    val notify: (Int) -> Unit = { message ->
        scope.launch {
            snackbars.currentSnackbarData?.dismiss()
            snackbars.showSnackbar(resources.getString(message))
        }
    }
    val goBack: () -> Unit = { if (page == startPage) onClose() else page = startPage }

    // Back from a sub-page returns to the list; back on the first page leaves, as the system expects.
    BackHandler(enabled = page != startPage) { page = startPage }

    Scaffold(
        topBar = { TopBar(title = stringResource(page.title), onBack = goBack) },
        snackbarHost = { SnackbarHost(snackbars) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        if (state == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            val settings = state.settings
            when (page) {
                SettingsPage.HOME -> HomePage(state, padding, onOpen = { page = it })
                SettingsPage.LANGUAGES -> LanguagesPage(settings, actions, padding)
                SettingsPage.TYPING -> TypingPage(settings, actions, padding)
                SettingsPage.APPEARANCE -> AppearancePage(settings, actions, padding)
                SettingsPage.FEEDBACK -> FeedbackPage(settings, actions, padding)
                SettingsPage.VOICE -> VoicePage(settings, actions, padding)
                SettingsPage.SHORTCUTS -> ShortcutsPage(state.shortcuts, actions, padding, notify)
                SettingsPage.TEMPLATES -> TemplatesPage(state.templates, actions, padding, notify)
                SettingsPage.CONVERTER -> ConverterPage(converter, padding, notify)
                SettingsPage.PRIVACY -> PrivacyPage(state, actions, padding, notify)
                SettingsPage.ABOUT -> AboutPage(padding)
            }
        }
    }
}

/** A scrolling page. The padding is inside the scroll, so content can pass under the system bars. */
@Composable
private fun Page(padding: PaddingValues, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding),
    ) {
        content()
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun languageName(language: InputLanguage): String = stringResource(
    when (language) {
        InputLanguage.NEPALI_ROMAN -> R.string.settings_lang_roman
        InputLanguage.NEPALI_DEVANAGARI -> R.string.settings_lang_devanagari
        InputLanguage.ENGLISH -> R.string.settings_lang_english
    },
)

@Composable
private fun themeName(mode: ThemeMode): String = stringResource(
    when (mode) {
        ThemeMode.SYSTEM -> R.string.settings_look_theme_system
        ThemeMode.LIGHT -> R.string.settings_look_theme_light
        ThemeMode.DARK -> R.string.settings_look_theme_dark
    },
)

@Composable
private fun HomePage(state: SettingsUiState, padding: PaddingValues, onOpen: (SettingsPage) -> Unit) {
    val settings = state.settings
    Page(padding) {
        val languages = settings.languageCycle.map { languageName(it) }.joinToString(", ")
        NavRow(stringResource(R.string.settings_home_languages), languages) { onOpen(SettingsPage.LANGUAGES) }
        RowDivider()
        NavRow(stringResource(R.string.settings_home_typing), stringResource(R.string.settings_home_typing_summary)) {
            onOpen(SettingsPage.TYPING)
        }
        RowDivider()
        NavRow(stringResource(R.string.settings_home_appearance), themeName(settings.appearance.themeMode)) {
            onOpen(SettingsPage.APPEARANCE)
        }
        RowDivider()
        NavRow(stringResource(R.string.settings_home_feedback), stringResource(R.string.settings_home_feedback_summary)) {
            onOpen(SettingsPage.FEEDBACK)
        }
        RowDivider()
        NavRow(stringResource(R.string.settings_home_voice), stringResource(R.string.settings_home_voice_summary)) {
            onOpen(SettingsPage.VOICE)
        }
        RowDivider()
        NavRow(
            stringResource(R.string.settings_home_shortcuts),
            stringResource(R.string.settings_shortcuts_count, state.shortcuts.size),
        ) { onOpen(SettingsPage.SHORTCUTS) }
        RowDivider()
        NavRow(
            stringResource(R.string.settings_home_templates),
            stringResource(R.string.settings_templates_summary, LetterTemplates.BUILT_IN.size, state.templates.size),
        ) { onOpen(SettingsPage.TEMPLATES) }
        RowDivider()
        NavRow(stringResource(R.string.settings_home_converter), stringResource(R.string.settings_home_converter_summary)) {
            onOpen(SettingsPage.CONVERTER)
        }
        RowDivider()
        val privacy = if (settings.incognito) {
            stringResource(R.string.settings_privacy_incognito_on)
        } else {
            stringResource(R.string.settings_privacy_learned, state.learnedWords)
        }
        NavRow(stringResource(R.string.settings_home_privacy), privacy) { onOpen(SettingsPage.PRIVACY) }
        RowDivider()
        NavRow(stringResource(R.string.settings_home_about), AboutInfo.DEVELOPER) { onOpen(SettingsPage.ABOUT) }
        Spacer(Modifier.height(16.dp))
        PromiseCard()
    }
}

/** The one promise every page about privacy starts from: nothing typed leaves the phone. */
@Composable
private fun PromiseCard() {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_home_offline),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun LanguagesPage(settings: KeyboardSettings, actions: SettingsActions, padding: PaddingValues) {
    Page(padding) {
        SectionTitle(stringResource(R.string.settings_lang_section_keyboards))
        val summaries = mapOf(
            InputLanguage.NEPALI_ROMAN to R.string.settings_lang_roman_summary,
            InputLanguage.NEPALI_DEVANAGARI to R.string.settings_lang_devanagari_summary,
            InputLanguage.ENGLISH to R.string.settings_lang_english_summary,
        )
        InputLanguage.entries.forEach { language ->
            SwitchRow(
                title = languageName(language),
                summary = stringResource(summaries.getValue(language)),
                checked = language in settings.enabledLanguages,
                // The last language cannot be switched off: a keyboard with no language types nothing.
                enabled = !SettingsRules.isLastLanguage(settings, language),
                onChange = { on -> actions.update { SettingsRules.setLanguageEnabled(it, language, on) } },
            )
        }
        Note(stringResource(R.string.settings_lang_note))

        SectionTitle(stringResource(R.string.settings_lang_section_nepali))
        SwitchRow(
            title = stringResource(R.string.settings_lang_digits),
            summary = stringResource(R.string.settings_lang_digits_summary),
            checked = settings.typing.nepaliDigits,
            onChange = { on -> actions.update { it.copy(typing = it.typing.copy(nepaliDigits = on)) } },
        )
        SwitchRow(
            title = stringResource(R.string.settings_lang_purna),
            summary = stringResource(R.string.settings_lang_purna_summary),
            checked = settings.typing.nepaliPurnaBiram,
            onChange = { on -> actions.update { it.copy(typing = it.typing.copy(nepaliPurnaBiram = on)) } },
        )
    }
}

@Composable
private fun TypingPage(settings: KeyboardSettings, actions: SettingsActions, padding: PaddingValues) {
    val typing = settings.typing
    Page(padding) {
        SectionTitle(stringResource(R.string.settings_typing_section_words))
        SwitchRow(
            title = stringResource(R.string.settings_typing_suggestions),
            summary = stringResource(R.string.settings_typing_suggestions_summary),
            checked = typing.suggestionsEnabled,
            onChange = { on -> actions.update { it.copy(typing = it.typing.copy(suggestionsEnabled = on)) } },
        )
        SwitchRow(
            title = stringResource(R.string.settings_typing_autocorrect),
            summary = stringResource(R.string.settings_typing_autocorrect_summary),
            checked = typing.autoCorrectEnabled,
            onChange = { on -> actions.update { it.copy(typing = it.typing.copy(autoCorrectEnabled = on)) } },
        )
        SwitchRow(
            title = stringResource(R.string.settings_typing_next_word),
            checked = typing.nextWordPrediction,
            enabled = typing.suggestionsEnabled,
            onChange = { on -> actions.update { it.copy(typing = it.typing.copy(nextWordPrediction = on)) } },
        )
        SwitchRow(
            title = stringResource(R.string.settings_typing_learning),
            summary = stringResource(R.string.settings_typing_learning_summary),
            checked = typing.learningEnabled,
            onChange = { on -> actions.update { it.copy(typing = it.typing.copy(learningEnabled = on)) } },
        )
        SwitchRow(
            title = stringResource(R.string.settings_typing_shortcuts),
            summary = stringResource(R.string.settings_typing_shortcuts_summary),
            checked = typing.shortcutsEnabled,
            onChange = { on -> actions.update { it.copy(typing = it.typing.copy(shortcutsEnabled = on)) } },
        )
        SwitchRow(
            title = stringResource(R.string.settings_typing_amount),
            summary = stringResource(R.string.settings_typing_amount_summary),
            checked = typing.amountInWords,
            onChange = { on -> actions.update { it.copy(typing = it.typing.copy(amountInWords = on)) } },
        )
        SwitchRow(
            title = stringResource(R.string.settings_typing_respect),
            summary = stringResource(R.string.settings_typing_respect_summary),
            checked = typing.respectLevels,
            onChange = { on -> actions.update { it.copy(typing = it.typing.copy(respectLevels = on)) } },
        )

        SectionTitle(stringResource(R.string.settings_typing_section_gestures))
        SwitchRow(
            title = stringResource(R.string.settings_typing_glide),
            summary = stringResource(R.string.settings_typing_glide_summary),
            checked = typing.glideTypingEnabled,
            onChange = { on -> actions.update { it.copy(typing = it.typing.copy(glideTypingEnabled = on)) } },
        )
        SwitchRow(
            title = stringResource(R.string.settings_typing_trail),
            checked = typing.showGlideTrail,
            enabled = typing.glideTypingEnabled,
            onChange = { on -> actions.update { it.copy(typing = it.typing.copy(showGlideTrail = on)) } },
        )
        SwitchRow(
            title = stringResource(R.string.settings_typing_cursor),
            checked = typing.spaceBarCursorControl,
            onChange = { on -> actions.update { it.copy(typing = it.typing.copy(spaceBarCursorControl = on)) } },
        )

        SectionTitle(stringResource(R.string.settings_typing_section_punctuation))
        SwitchRow(
            title = stringResource(R.string.settings_typing_double_space),
            checked = typing.doubleSpacePeriod,
            onChange = { on -> actions.update { it.copy(typing = it.typing.copy(doubleSpacePeriod = on)) } },
        )
        SwitchRow(
            title = stringResource(R.string.settings_typing_capitalize),
            checked = typing.autoCapitalizeEnglish,
            onChange = { on -> actions.update { it.copy(typing = it.typing.copy(autoCapitalizeEnglish = on)) } },
        )
    }
}

@Composable
private fun AppearancePage(settings: KeyboardSettings, actions: SettingsActions, padding: PaddingValues) {
    // The preview follows the sliders while they are dragged; the file is written when they stop.
    var draft by remember(settings.appearance) { mutableStateOf(settings.appearance) }
    val saved = settings.appearance
    fun save(change: (AppearanceSettings) -> AppearanceSettings) = actions.update { it.copy(appearance = change(it.appearance)) }

    Page(padding) {
        SectionTitle(stringResource(R.string.settings_look_preview))
        KeyboardPreview(
            appearance = draft,
            language = settings.lastLanguage,
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(12.dp)),
        )

        SectionTitle(stringResource(R.string.settings_look_theme))
        ThemeButtons(selected = saved.themeMode, onSelect = { mode -> save { it.copy(themeMode = mode) } })
        Note(stringResource(R.string.settings_look_theme_note))
        SwitchRow(
            title = stringResource(R.string.settings_look_contrast),
            summary = stringResource(R.string.settings_look_contrast_summary),
            checked = saved.highContrast,
            onChange = { on -> save { it.copy(highContrast = on) } },
        )

        SectionTitle(stringResource(R.string.settings_look_section_size))
        val percent: @Composable (Float) -> String = { stringResource(R.string.settings_percent, SettingsRules.percent(it)) }
        val heightLabels = sliderLabels(AppearanceSettings.MIN_HEIGHT_SCALE, AppearanceSettings.MAX_HEIGHT_SCALE, percent)
        SliderRow(
            title = stringResource(R.string.settings_look_height),
            value = saved.heightScale,
            range = AppearanceSettings.MIN_HEIGHT_SCALE..AppearanceSettings.MAX_HEIGHT_SCALE,
            steps = HEIGHT_STEPS,
            valueLabel = { heightLabels(SettingsRules.withHeightScale(saved, it).heightScale) },
            onPreview = { draft = SettingsRules.withHeightScale(draft, it) },
            onCommit = { scale -> save { SettingsRules.withHeightScale(it, scale) } },
        )
        val labelLabels = sliderLabels(AppearanceSettings.MIN_LABEL_SCALE, AppearanceSettings.MAX_LABEL_SCALE, percent)
        SliderRow(
            title = stringResource(R.string.settings_look_label),
            value = saved.labelScale,
            range = AppearanceSettings.MIN_LABEL_SCALE..AppearanceSettings.MAX_LABEL_SCALE,
            steps = LABEL_STEPS,
            valueLabel = { labelLabels(SettingsRules.withLabelScale(saved, it).labelScale) },
            onPreview = { draft = SettingsRules.withLabelScale(draft, it) },
            onCommit = { scale -> save { SettingsRules.withLabelScale(it, scale) } },
        )

        SectionTitle(stringResource(R.string.settings_look_section_keys))
        SwitchRow(
            title = stringResource(R.string.settings_look_number_row),
            checked = saved.showNumberRow,
            onChange = { on -> save { it.copy(showNumberRow = on) } },
        )
        SwitchRow(
            title = stringResource(R.string.settings_look_borders),
            checked = saved.keyBorders,
            onChange = { on -> save { it.copy(keyBorders = on) } },
        )
        SwitchRow(
            title = stringResource(R.string.settings_look_hints),
            summary = stringResource(R.string.settings_look_hints_summary),
            checked = saved.showKeyHints,
            onChange = { on -> save { it.copy(showKeyHints = on) } },
        )
    }
}

/**
 * Three buttons side by side: the whole choice is seen at once, one tap changes it, and the
 * sample keyboard above shows the result.
 */
@Composable
private fun ThemeButtons(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val modes = SettingsRules.THEME_BUTTONS
    SingleChoiceSegmentedButtonRow(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        modes.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = selected == mode,
                onClick = { onSelect(mode) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                // No tick: the chosen button is filled, and three Devanagari names need the room.
                icon = {},
            ) {
                Text(themeName(mode), maxLines = 1)
            }
        }
    }
}

/**
 * Slider labels are needed outside composition (while dragging), so every label a slider can
 * show is resolved up front: one per five-percent stop.
 */
@Composable
private fun sliderLabels(min: Float, max: Float, label: @Composable (Float) -> String): (Float) -> String {
    val first = SettingsRules.percent(min)
    val last = SettingsRules.percent(max)
    val labels = HashMap<Int, String>()
    var stop = first
    while (stop <= last) {
        labels[stop] = label(stop / 100f)
        stop += PERCENT_STEP
    }
    return { value -> labels[SettingsRules.percent(value)] ?: "" }
}

@Composable
private fun FeedbackPage(settings: KeyboardSettings, actions: SettingsActions, padding: PaddingValues) {
    val feedback = settings.feedback
    Page(padding) {
        SectionTitle(stringResource(R.string.settings_feedback_haptic))
        val names = mapOf(
            HapticStrength.OFF to R.string.settings_haptic_off,
            HapticStrength.SYSTEM to R.string.settings_haptic_system,
            HapticStrength.LIGHT to R.string.settings_haptic_light,
            HapticStrength.MEDIUM to R.string.settings_haptic_medium,
            HapticStrength.STRONG to R.string.settings_haptic_strong,
        )
        Column(Modifier.selectableGroup()) {
            HapticStrength.entries.forEach { strength ->
                ChoiceRow(
                    title = stringResource(names.getValue(strength)),
                    selected = feedback.haptic == strength,
                    onSelect = { actions.update { it.copy(feedback = it.feedback.copy(haptic = strength)) } },
                )
            }
        }

        SectionTitle(stringResource(R.string.settings_feedback_section_sound))
        SwitchRow(
            title = stringResource(R.string.settings_feedback_sound),
            checked = feedback.soundOn,
            onChange = { on -> actions.update { it.copy(feedback = it.feedback.copy(soundOn = on)) } },
        )
        val volumeLabels = sliderLabels(0f, 1f) { stringResource(R.string.settings_percent, SettingsRules.percent(it)) }
        SliderRow(
            title = stringResource(R.string.settings_feedback_volume),
            value = feedback.soundVolume,
            range = 0f..1f,
            steps = VOLUME_STEPS,
            enabled = feedback.soundOn,
            valueLabel = { volumeLabels(SettingsRules.snapVolume(it)) },
            onCommit = { volume -> actions.update { it.copy(feedback = it.feedback.copy(soundVolume = SettingsRules.snapVolume(volume))) } },
        )

        SectionTitle(stringResource(R.string.settings_feedback_section_popup))
        SwitchRow(
            title = stringResource(R.string.settings_feedback_popup),
            summary = stringResource(R.string.settings_feedback_popup_summary),
            checked = feedback.keyPopup,
            onChange = { on -> actions.update { it.copy(feedback = it.feedback.copy(keyPopup = on)) } },
        )
    }
}

@Composable
private fun VoicePage(settings: KeyboardSettings, actions: SettingsActions, padding: PaddingValues) {
    Page(padding) {
        SwitchRow(
            title = stringResource(R.string.settings_voice_offline),
            summary = stringResource(R.string.settings_voice_offline_summary),
            checked = settings.voice.preferOffline,
            onChange = { on -> actions.update { it.copy(voice = it.voice.copy(preferOffline = on)) } },
        )
        SectionTitle(stringResource(R.string.settings_voice_section_about))
        Note(stringResource(R.string.settings_voice_note_service))
        Note(stringResource(R.string.settings_voice_note_permission))
        Note(stringResource(R.string.settings_voice_note_private))
    }
}

@Composable
private fun PrivacyPage(state: SettingsUiState, actions: SettingsActions, padding: PaddingValues, notify: (Int) -> Unit) {
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    Page(padding) {
        SwitchRow(
            title = stringResource(R.string.settings_privacy_incognito),
            summary = stringResource(R.string.settings_privacy_incognito_summary),
            checked = state.settings.incognito,
            onChange = { on -> actions.update { it.copy(incognito = on) } },
        )

        SectionTitle(stringResource(R.string.settings_privacy_section_learned))
        Text(
            text = stringResource(R.string.settings_privacy_learned, state.learnedWords),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        Note(stringResource(R.string.settings_privacy_learned_note))
        // One tap, as a privacy control should be: learned words can simply be learned again.
        Button(
            onClick = {
                actions.clearLearnedData { ok ->
                    notify(if (ok) R.string.settings_privacy_cleared else R.string.settings_storage_failed)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(stringResource(R.string.settings_privacy_clear))
        }

        SectionTitle(stringResource(R.string.settings_privacy_section_reset))
        Note(stringResource(R.string.settings_privacy_reset_note))
        OutlinedButton(
            onClick = { confirmReset = true },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(stringResource(R.string.settings_privacy_reset))
        }

        SectionTitle(stringResource(R.string.settings_privacy_section_promises))
        Note(stringResource(R.string.settings_home_offline))
        Note(stringResource(R.string.settings_privacy_never))
        Note(stringResource(R.string.settings_privacy_backup))
        Note(stringResource(R.string.settings_privacy_voice))
    }

    if (confirmReset) {
        // Shortcuts are typed in by hand and cannot be learned back, so this one asks first.
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.settings_privacy_reset_title)) },
            text = { Text(stringResource(R.string.settings_privacy_reset_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmReset = false
                        actions.resetEverything { ok ->
                            notify(if (ok) R.string.settings_privacy_reset_done else R.string.settings_storage_failed)
                        }
                    },
                ) { Text(stringResource(R.string.settings_privacy_reset_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.settings_cancel)) }
            },
        )
    }
}

/** Who made the keyboard and which version this is: the first thing anyone opens settings to find. */
@Composable
private fun AboutPage(padding: PaddingValues) {
    val context = LocalContext.current
    val name = remember(context) { AboutInfo.appName(context) }
    val version = remember(context) { AboutInfo.versionName(context) }
    var licenceOpen by rememberSaveable { mutableStateOf(false) }
    Page(padding) {
        Text(
            text = name,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp),
        )
        if (version.isNotEmpty()) {
            Text(
                text = stringResource(R.string.settings_about_version, version),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }

        // Labelled, not just printed under the name: it answers who made this.
        SectionTitle(stringResource(R.string.settings_about_developer))
        // Can be pressed and copied: a name and a web address are things people pass on.
        SelectionContainer {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                listOf(AboutInfo.DEVELOPER, stringResource(R.string.settings_about_address), AboutInfo.WEBSITE).forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }

        SectionTitle(stringResource(R.string.settings_about_section_privacy))
        Spacer(Modifier.height(8.dp))
        PromiseCard()
        Spacer(Modifier.height(8.dp))
        Note(stringResource(R.string.settings_privacy_never))
        Note(stringResource(R.string.settings_privacy_voice))

        // The licence of the project the Preeti table comes from asks for its notice to be kept
        // with every copy, and the app is a copy.
        SectionTitle(stringResource(R.string.settings_about_section_credits))
        Note(
            stringResource(
                R.string.settings_about_preeti_credit,
                ThirdPartyNotices.PREETI_SOURCE,
                ThirdPartyNotices.PREETI_SOURCE_AUTHORS,
            ),
        )
        TextButton(onClick = { licenceOpen = true }, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(stringResource(R.string.settings_about_licence_show))
        }
    }

    if (licenceOpen) {
        AlertDialog(
            onDismissRequest = { licenceOpen = false },
            title = { Text(ThirdPartyNotices.PREETI_SOURCE) },
            text = {
                SelectionContainer {
                    Text(
                        text = ThirdPartyNotices.PREETI_SOURCE_LICENCE,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { licenceOpen = false }) { Text(stringResource(R.string.settings_template_close)) }
            },
        )
    }
}

private const val PERCENT_STEP = 5
private const val HEIGHT_STEPS = 9
private const val LABEL_STEPS = 8
private const val VOLUME_STEPS = 19
