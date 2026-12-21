package com.shuddhatype.core.ime

import android.content.ActivityNotFoundException
import android.content.ClipDescription
import android.content.Intent
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.net.Uri
import android.os.Build
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import com.shuddhatype.core.common.DefaultDispatcherProvider
import com.shuddhatype.core.common.DispatcherProvider
import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.SafeLog
import com.shuddhatype.core.gesture.GesturePoint
import com.shuddhatype.core.gesture.GlideDecoder
import com.shuddhatype.core.ime.feedback.KeyFeedback
import com.shuddhatype.core.ime.input.ControllerHost
import com.shuddhatype.core.ime.input.InputConnectionEditor
import com.shuddhatype.core.ime.input.KeyboardController
import com.shuddhatype.core.ime.input.KeyboardViewState
import com.shuddhatype.core.ime.layout.KeyAction
import com.shuddhatype.core.ime.layout.KeyFrame
import com.shuddhatype.core.ime.layout.KeyFrames
import com.shuddhatype.core.ime.lexicon.SeedLexicons
import com.shuddhatype.core.ime.privacy.EnterAction
import com.shuddhatype.core.ime.privacy.FieldPolicy
import com.shuddhatype.core.ime.privacy.FieldPolicyEvaluator
import com.shuddhatype.core.ime.sticker.StickerFiles
import com.shuddhatype.core.ime.sticker.StickerMaker
import com.shuddhatype.core.ime.sticker.StickerText
import com.shuddhatype.core.ime.view.Chip
import com.shuddhatype.core.ime.view.EmojiPadView
import com.shuddhatype.core.ime.view.KeyboardRootView
import com.shuddhatype.core.ime.view.KeyboardView
import com.shuddhatype.core.ime.view.SuggestionStripView
import com.shuddhatype.core.nepali.LetterTemplate
import com.shuddhatype.core.nepali.LetterTemplates
import com.shuddhatype.core.suggest.DefaultSuggestionEngine
import com.shuddhatype.core.suggest.LearningRecorder
import com.shuddhatype.core.suggest.PersonalModel
import com.shuddhatype.core.suggest.ShortcutIndex
import com.shuddhatype.core.suggest.SuggestionRequest
import com.shuddhatype.core.theme.ThemeManager
import com.shuddhatype.core.theme.ThemeResolver
import com.shuddhatype.core.transliteration.RomanToDevanagari
import com.shuddhatype.core.voice.AndroidSpeechEngine
import com.shuddhatype.core.voice.EditorField
import com.shuddhatype.core.voice.MainThreadVoiceTimer
import com.shuddhatype.core.voice.MicPermission
import com.shuddhatype.core.voice.VoiceError
import com.shuddhatype.core.voice.VoiceInputController
import com.shuddhatype.core.voice.VoicePhase
import com.shuddhatype.core.voice.VoiceResult
import com.shuddhatype.core.voice.VoiceResultSink
import com.shuddhatype.core.voice.VoiceState
import com.shuddhatype.core.voice.VoiceUnavailableReason
import com.shuddhatype.data.storage.ShuddhaStorage
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The keyboard service. It owns nothing clever: it builds the parts, passes events between the
 * views, the [KeyboardController] and storage, and cleans up.
 *
 * Threads: views, the controller and the InputConnection are touched on the main thread only.
 * Word lists, the learned-word file and suggestion ranking run on background dispatchers, so a
 * key press never waits for disk or for a dictionary search.
 *
 * Leaks: every coroutine lives in [scope], cancelled in [onDestroy]; the InputConnection is
 * looked up per call and never stored; the view is dropped when the service is destroyed.
 */
class ShuddhaInputMethodService : InputMethodService() {
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.main)

    private lateinit var storage: ShuddhaStorage
    private lateinit var lexicons: SeedLexicons
    private lateinit var controller: KeyboardController
    private lateinit var recorder: LearningRecorder
    private lateinit var themes: ThemeManager
    private lateinit var voice: VoiceInputController
    private lateinit var feedback: KeyFeedback
    private val personal = PersonalModel()
    private val shortcuts = ShortcutIndex()

    /** What the ढाँचा key offers. The built-in letters until the user's own have been read. */
    private var letters: List<LetterTemplate> = LetterTemplates.BUILT_IN

    /** The emoji used lately, newest first. Empty until the saved ones have been read. */
    private var recentEmoji: List<String> = emptyList()

    private var root: KeyboardRootView? = null
    private var settings = KeyboardSettings()
    private var settingsLoaded = false
    private var field = EditorField(InputType.TYPE_NULL)
    private var inputActive = false
    private var selectionStart = 0
    private var selectionEnd = 0

    private var snippetMode = false
    private var notice: CharSequence? = null
    private var noticeJob: Job? = null

    private var glideFrames: KeyFrames? = null
    private var decoder: GlideDecoder? = null
    private var decoderFor: Pair<KeyFrames, InputLanguage>? = null
    private var decoderJob: Job? = null

    /** The sticker being drawn and handed over, if any. One at a time. */
    private var stickerJob: Job? = null

    /** Newest request wins; an equal request typed again is still delivered. */
    private val suggestionRequests =
        MutableSharedFlow<SuggestionRequest?>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    // ---- Service life cycle ----------------------------------------------------------------

    override fun onCreate() {
        super.onCreate()
        storage = ShuddhaStorage.get(this, dispatchers)
        lexicons = SeedLexicons(assets)
        feedback = KeyFeedback(this)
        val engine = DefaultSuggestionEngine(lexicons, RomanToDevanagari(), personal, shortcuts)
        recorder = LearningRecorder(personal, storage.personalModel, scope, dispatchers.io)
        val editor = InputConnectionEditor(
            connection = { currentInputConnection },
            editorInfo = { currentInputEditorInfo },
            hasSelection = { selectionStart != selectionEnd },
            sendKey = { keyCode -> sendDownUpKeyEvents(keyCode) },
        )
        controller = KeyboardController(editor, host, engine, RomanToDevanagari())
        themes = ThemeManager(storage.settings.settings, scope, ThemeResolver.isNightMode(resources.configuration.uiMode))
        voice = VoiceInputController(AndroidSpeechEngine(this), { MicPermission.isGranted(this) }, voiceSink, MainThreadVoiceTimer())

        // Edge to edge: the keyboard draws behind the navigation bar and pads itself (see KeyboardRootView).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.window?.let { WindowCompat.setDecorFitsSystemWindows(it, false) }
        }

        scope.launch(dispatchers.io) {
            try {
                lexicons.load()
            } catch (e: Exception) {
                SafeLog.w(TAG, e) { "Word lists could not be read" }
            }
            withContext(dispatchers.main) { refreshDecoder() }
        }
        scope.launch(dispatchers.io) {
            try {
                personal.load(storage.personalModel.load())
            } catch (e: Exception) {
                SafeLog.w(TAG, e) { "Learned words could not be read" }
            }
        }
        // Sticker pictures that have long been read by the chat app they were sent to.
        scope.launch(dispatchers.io) {
            try {
                StickerFiles.sweep(this@ShuddhaInputMethodService)
            } catch (e: Exception) {
                SafeLog.w(TAG, e) { "Old stickers could not be removed" }
            }
        }
        scope.launch { storage.settings.settings.collect(::onSettings) }
        scope.launch {
            storage.shortcuts.shortcuts.collect { list ->
                shortcuts.update(list)
                if (snippetMode) render(controller.state)
            }
        }
        scope.launch {
            storage.templates.templates.collect { saved ->
                letters = LetterTemplates.merged(saved.map { LetterTemplate(it.name, it.body) })
            }
        }
        scope.launch {
            storage.recentEmoji.recent.collect { list ->
                recentEmoji = list
                root?.emoji?.setRecent(list)
            }
        }
        // "Clear learned data" in settings: forget in memory too, at once.
        scope.launch { storage.personalModel.clearedAtMillis.distinctUntilChanged().drop(1).collect { personal.clear() } }
        scope.launch { themes.theme.collect { applyLook() } }
        scope.launch { voice.state.collect(::onVoiceState) }
        scope.launch {
            suggestionRequests.collectLatest { request ->
                if (request != null) {
                    val result = withContext(dispatchers.default) { engine.suggest(request) }
                    controller.onSuggestions(request, result)
                }
            }
        }
    }

    override fun onDestroy() {
        voice.release()
        root = null
        decoder = null
        // Cancelling the scope also writes out any learned words still waiting (LearningRecorder).
        scope.cancel()
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        val view = KeyboardRootView(this)
        view.strip.setDescriptions(getString(R.string.ime_desc_tools), getString(R.string.ime_desc_mic))
        view.keys.listener = keyListener
        view.strip.listener = stripListener
        view.chips.onChip = ::onChip
        view.emoji.listener = emojiListener
        view.emoji.setRecent(recentEmoji)
        root = view
        glideFrames = null
        decoderFor = null
        decoder = null
        applyLook()
        return view
    }

    /** No full-screen typing box in landscape: the user keeps seeing the app. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onConfigurationChanged(newConfig: Configuration) {
        themes.onUiModeChanged(newConfig.uiMode)
        super.onConfigurationChanged(newConfig)
    }

    // ---- Field life cycle ------------------------------------------------------------------

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val hint = listOfNotNull(info.hintText, info.label).joinToString(" ").ifEmpty { null }
        field = EditorField(info.inputType, info.imeOptions, hint)
        selectionStart = info.initialSelStart
        selectionEnd = info.initialSelEnd
        inputActive = true
        snippetMode = false
        root?.showTools(false)
        clearNotice()
        val current = effectiveSettings()
        voice.onFieldChanged(field, current.incognito)
        controller.onStartInput(policyFor(current), EnterAction.from(info.imeOptions), current)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        leaveField()
        super.onFinishInputView(finishingInput)
    }

    override fun onFinishInput() {
        leaveField()
        super.onFinishInput()
    }

    override fun onWindowHidden() {
        voice.cancel()
        super.onWindowHidden()
    }

    private fun leaveField() {
        if (!inputActive) return
        inputActive = false
        voice.cancel()
        controller.onFinishInput()
        root?.showPreview(null)
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        selectionStart = newSelStart
        selectionEnd = newSelEnd
        if (inputActive) controller.onSelectionChanged(newSelStart, newSelEnd, candidatesStart, candidatesEnd)
    }

    // ---- Settings and look -----------------------------------------------------------------

    private fun onSettings(new: KeyboardSettings) {
        settings = new
        settingsLoaded = true
        feedback.settings = new.feedback
        if (inputActive) {
            voice.onFieldChanged(field, new.incognito)
            controller.onSettingsChanged(new, policyFor(new))
        }
        applyLook()
    }

    /** Until the saved settings have been read, behave as in incognito: learn nothing. */
    private fun effectiveSettings(): KeyboardSettings = if (settingsLoaded) settings else settings.copy(incognito = true)

    private fun policyFor(current: KeyboardSettings): FieldPolicy = FieldPolicyEvaluator.evaluate(field, current)

    private fun applyLook() {
        val view = root ?: return
        val theme = themes.theme.value
        view.setLook(theme, settings.appearance)
        window.window?.let { w ->
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                @Suppress("DEPRECATION")
                w.navigationBarColor = theme.palette.background
            }
            WindowInsetsControllerCompat(w, view).isAppearanceLightNavigationBars = !theme.isDark
        }
        render(controller.state)
    }

    private fun render(state: KeyboardViewState) {
        val view = root ?: return
        view.keys.glideEnabled = state.glideAllowed
        view.keys.showTrail = settings.typing.showGlideTrail
        view.keys.cursorControl = settings.typing.spaceBarCursorControl
        view.keys.showHints = settings.appearance.showKeyHints
        // No letter pop-ups in a password field: they would show the password to onlookers.
        view.keys.previewEnabled = settings.feedback.keyPopup && !state.secret
        view.renderKeys(state)
        val dictation = voice.state.value as? VoiceState.Listening
        val listening = dictation != null
        view.strip.render(
            state = state.strip,
            message = notice ?: dictation?.let(::voiceStatusText),
            privateNotice = getString(R.string.ime_private_field),
            micVisible = !state.secret,
            micActive = listening,
        )
        if (view.toolsShown) view.chips.render(if (snippetMode) snippetChips() else toolChips(state, listening))
        refreshDecoder()
    }

    // ---- Controller host -------------------------------------------------------------------

    private val host = object : ControllerHost {
        override fun render(state: KeyboardViewState) = this@ShuddhaInputMethodService.render(state)

        override fun requestSuggestions(request: SuggestionRequest) {
            suggestionRequests.tryEmit(request)
        }

        override fun cancelSuggestions() {
            suggestionRequests.tryEmit(null)
        }

        override fun learn(word: String, previous: String?, phoneticKey: String?) =
            recorder.onWordCommitted(word, previous, phoneticKey)

        override fun onShortcutUsed(id: Long) {
            scope.launch { storage.shortcuts.recordUse(id) }
        }

        override fun onLanguageChanged(language: InputLanguage) {
            scope.launch { storage.settings.update { it.copy(lastLanguage = language) } }
        }

        override fun onDictationInterrupted() = voice.cancel()

        override fun letters(): List<LetterTemplate> = letters

        override fun onEmojiUsed(emoji: String) {
            scope.launch { storage.recentEmoji.recordUse(emoji) }
        }
    }

    // ---- Keys ------------------------------------------------------------------------------

    private val keyListener = object : KeyboardView.Listener {
        override fun onPress(action: KeyAction) {
            root?.let { feedback.keyPressed(it.keys, action) }
            clearNotice()
        }

        override fun onKey(action: KeyAction) {
            endDictation()
            controller.onKey(action)
        }

        override fun onGlide(points: List<GesturePoint>, fallback: KeyAction?) {
            endDictation()
            // Decoded here, not in the background, so a tap right after the glide cannot overtake it.
            val candidates = if (controller.state.glideAllowed) decoder?.decode(points, GLIDE_CANDIDATES).orEmpty() else emptyList()
            if (candidates.isNotEmpty()) controller.onGlide(candidates) else fallback?.let(controller::onKey)
        }

        override fun onSpaceSwipe(steps: Int) {
            endDictation()
            controller.onCursorMove(steps)
        }

        override fun onSpaceLongPress() {
            getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
        }

        override fun onPreview(frame: KeyFrame?) {
            root?.showPreview(frame)
        }

        override fun onFramesChanged(frames: KeyFrames) {
            glideFrames = frames
            refreshDecoder()
        }
    }

    // ---- Emoji pad -------------------------------------------------------------------------

    private val emojiListener = object : EmojiPadView.Listener {
        override fun onEmoji(emoji: String) {
            root?.let { feedback.keyPressed(it.emoji, KeyAction.Input(emoji)) }
            clearNotice()
            endDictation()
            controller.onEmoji(emoji)
        }

        override fun onPadKey(action: KeyAction) {
            root?.let { feedback.keyPressed(it.emoji, action) }
            clearNotice()
            endDictation()
            controller.onKey(action)
        }

        override fun stickerSource(): String = stickerLine()

        override fun stickersFit(): Boolean = fieldTakesPictures()

        override fun onStickerPicked(text: String, style: Int) {
            root?.let { feedback.keyPressed(it.emoji, KeyAction.Enter) }
            clearNotice()
            endDictation()
            sendSticker(text, style)
        }
    }

    // ---- Word stickers ---------------------------------------------------------------------

    /**
     * The line the cursor stands on: the words a sticker is made of. Read only when the sticker
     * tab asks for it, never where the field is secret, and kept nowhere.
     */
    private fun stickerLine(): String {
        val state = controller.state
        if (!inputActive || state.sensitiveField || state.secret) return ""
        val connection = currentInputConnection ?: return ""
        return StickerText.lineAtCursor(
            connection.getTextBeforeCursor(StickerText.MAX_CHARS, 0),
            connection.getTextAfterCursor(StickerText.MAX_CHARS, 0),
        )
    }

    /** True where the text box says it takes pictures (a chat box does; most others do not). */
    private fun fieldTakesPictures(): Boolean {
        val info = currentInputEditorInfo ?: return false
        return inputActive && StickerFiles.takesPng(EditorInfoCompat.getContentMimeTypes(info))
    }

    /**
     * Draws the sticker at full size, saves it where only this app can read it, and hands that
     * one picture to the app being typed in. The words already in the box are left alone.
     */
    private fun sendSticker(text: String, style: Int) {
        val target = currentInputEditorInfo
        if (target == null || !fieldTakesPictures()) {
            flash(R.string.ime_sticker_not_here)
            return
        }
        // A second tap while the first picture is still being written must not send two.
        if (stickerJob?.isActive == true) return
        if (!controller.onPictureSending()) return
        val app = target.packageName
        val fieldId = target.fieldId
        stickerJob = scope.launch {
            val uri = withContext(dispatchers.io) {
                val picture = StickerMaker.render(text, style) ?: return@withContext null
                try {
                    StickerFiles.write(this@ShuddhaInputMethodService, picture)
                } catch (e: IOException) {
                    SafeLog.w(TAG, e) { "A sticker could not be saved" }
                    null
                } finally {
                    picture.recycle()
                }
            }
            if (uri == null) {
                flash(R.string.ime_sticker_failed)
                return@launch
            }
            // The user may have left the text box while the picture was being drawn.
            val now = currentInputEditorInfo
            if (!inputActive || now == null || now.packageName != app || now.fieldId != fieldId) return@launch
            if (!commitSticker(uri, now)) flash(R.string.ime_sticker_not_sent)
        }
    }

    private fun commitSticker(uri: Uri, info: EditorInfo): Boolean {
        val connection = currentInputConnection ?: return false
        // The label is a fixed name, not the words on the sticker: other apps may show or log it.
        val description = ClipDescription(getString(R.string.ime_sticker_label), arrayOf(StickerFiles.MIME_PNG))
        return try {
            InputConnectionCompat.commitContent(
                connection,
                info,
                InputContentInfoCompat(uri, description, null),
                InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                null,
            )
        } catch (e: RuntimeException) {
            SafeLog.w(TAG, e) { "A sticker could not be handed over" }
            false
        }
    }

    /** Builds the glide decoder for the current keys and language, away from the main thread. */
    private fun refreshDecoder() {
        val frames = glideFrames ?: return
        val state = controller.state
        if (!state.glideAllowed) return
        val wanted = frames to state.language
        if (wanted == decoderFor) return
        val words = lexicons.glideWords(state.language)
        val geometry = frames.glideGeometry()
        if (words.isEmpty() || geometry == null) return
        decoderFor = wanted
        decoder = null
        decoderJob?.cancel()
        decoderJob = scope.launch {
            val built = withContext(dispatchers.default) { GlideDecoder(geometry, words) }
            if (decoderFor == wanted) decoder = built
        }
    }

    // ---- Strip and tools -------------------------------------------------------------------

    private val stripListener = object : SuggestionStripView.Listener {
        override fun onSuggestionTapped(index: Int) {
            root?.let { feedback.keyPressed(it.keys, KeyAction.Space) }
            endDictation()
            controller.onSuggestionPicked(index)
        }

        override fun onToolsTapped() {
            val view = root ?: return
            snippetMode = false
            view.showTools(!view.toolsShown)
            render(controller.state)
        }

        override fun onMicTapped() = toggleVoice()
    }

    private fun toolChips(state: KeyboardViewState, listening: Boolean): List<Chip> = listOf(
        Chip(ImeTool.VOICE.name, getString(R.string.ime_tool_voice), active = listening, available = state.voiceAllowed),
        Chip(ImeTool.SHORTCUTS.name, getString(R.string.ime_tool_shortcuts), available = state.snippetsAllowed),
        Chip(ImeTool.TRANSLATE.name, getString(R.string.ime_tool_translate), available = translationFits(state)),
        Chip(ImeTool.INCOGNITO.name, getString(R.string.ime_tool_incognito), active = settings.incognito),
        Chip(ImeTool.SETTINGS.name, getString(R.string.ime_tool_settings)),
    )

    private fun snippetChips(): List<Chip> = buildList {
        add(Chip(CHIP_BACK, getString(R.string.ime_tool_back)))
        shortcuts.all.take(MAX_SNIPPET_CHIPS).forEach { shortcut ->
            add(Chip(CHIP_SNIPPET + shortcut.id, shortcut.trigger + "  ·  " + shortcut.expansion.replace('\n', ' ').take(SNIPPET_PREVIEW)))
        }
        add(Chip(CHIP_ADD, getString(R.string.ime_snippet_add)))
    }

    /** Translation is never offered in a secret, numeric, address or private field. */
    private fun translationFits(state: KeyboardViewState): Boolean =
        !state.sensitiveField && !state.privateMode

    private fun onChip(chip: Chip) {
        val state = controller.state
        when {
            chip.id == CHIP_BACK -> snippetMode = false
            chip.id == CHIP_ADD -> if (!openApp(ImeIntents.ACTION_SHORTCUTS)) flash(R.string.ime_settings_missing)
            chip.id.startsWith(CHIP_SNIPPET) -> {
                val id = chip.id.removePrefix(CHIP_SNIPPET).toLongOrNull()
                endDictation()
                shortcuts.all.firstOrNull { it.id == id }?.let(controller::onInsertSnippet)
            }
            chip.id == ImeTool.VOICE.name -> toggleVoice()
            chip.id == ImeTool.SHORTCUTS.name ->
                if (state.snippetsAllowed) snippetMode = true else flash(R.string.ime_shortcuts_blocked)
            chip.id == ImeTool.INCOGNITO.name -> scope.launch { storage.settings.update { it.copy(incognito = !it.incognito) } }
            chip.id == ImeTool.SETTINGS.name ->
                if (!hook(ImeTool.SETTINGS, true) && !openApp(ImeIntents.ACTION_SETTINGS)) flash(R.string.ime_settings_missing)
            chip.id == ImeTool.TRANSLATE.name -> {
                val fits = translationFits(state)
                if (!hook(ImeTool.TRANSLATE, fits)) {
                    flash(if (fits) R.string.ime_translate_soon else R.string.ime_translate_blocked)
                }
            }
        }
        render(controller.state)
    }

    private fun hook(tool: ImeTool, fieldAllows: Boolean): Boolean =
        (application as? ImeToolHandlerProvider)?.imeToolHandler?.onImeTool(tool, this, fieldAllows) == true

    /** Opens a screen of this app only: the intent is pinned to our own package. */
    private fun openApp(action: String): Boolean = try {
        startActivity(Intent(action).setPackage(packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    private fun flash(messageRes: Int) = flash(getString(messageRes))

    private fun flash(message: CharSequence, millis: Long = NOTICE_MILLIS) {
        notice = message
        noticeJob?.cancel()
        noticeJob = scope.launch {
            delay(millis)
            notice = null
            render(controller.state)
        }
        render(controller.state)
    }

    private fun clearNotice() {
        if (notice == null) return
        notice = null
        noticeJob?.cancel()
        render(controller.state)
    }

    // ---- Voice -----------------------------------------------------------------------------

    private fun toggleVoice() {
        if (voice.state.value is VoiceState.Listening) {
            voice.stop()
            return
        }
        // The controller refuses in password, PIN, OTP, number, address and private fields;
        // the voice controller checks the field again itself before the microphone opens.
        if (!inputActive || !controller.onVoiceStarting()) {
            flash(R.string.ime_voice_blocked)
            return
        }
        val current = effectiveSettings()
        voice.start(field, controller.state.language, current.voice.preferOffline, current.incognito)
        if (voice.state.value !is VoiceState.Listening) controller.onVoiceEnded()
    }

    /** Typing takes over from dictation: the microphone closes and what was heard stays. */
    private fun endDictation() {
        if (voice.state.value is VoiceState.Listening) voice.cancel()
    }

    private val voiceSink = object : VoiceResultSink {
        override fun onPartial(text: String) = controller.onVoicePartial(text)

        override fun onFinal(result: VoiceResult) = controller.onVoiceFinal(result.text, result.learnableWords)

        override fun onPreviewEnded() = controller.onVoiceEnded()

        override fun onPermissionRequired() {
            try {
                startActivity(MicPermission.requestIntent(this@ShuddhaInputMethodService))
            } catch (e: RuntimeException) {
                SafeLog.w(TAG, e) { "Microphone permission screen could not be opened" }
            }
        }
    }

    /** What the strip says while a dictation runs. "Listening" only once the phone really is. */
    private fun voiceStatusText(state: VoiceState.Listening): String = getString(
        when (state.phase) {
            VoicePhase.STARTING -> R.string.ime_voice_starting
            VoicePhase.LISTENING -> R.string.ime_voice_listening
            VoicePhase.FINISHING -> R.string.ime_voice_finishing
        },
    )

    /** A sentence the user can act on, followed by the technical code to quote when asking for help. */
    private fun voiceErrorText(state: VoiceState.Error): String {
        val message = getString(
            when (state.error) {
                VoiceError.NO_MATCH, VoiceError.SPEECH_TIMEOUT -> R.string.ime_voice_no_match
                VoiceError.NETWORK -> R.string.ime_voice_network
                VoiceError.LANGUAGE_NOT_SUPPORTED -> R.string.ime_voice_language
                VoiceError.NO_RESPONSE -> R.string.ime_voice_no_response
                VoiceError.SERVICE_PERMISSION -> R.string.ime_voice_service_permission
                VoiceError.AUDIO, VoiceError.BUSY -> R.string.ime_voice_busy
                VoiceError.SERVICE, VoiceError.UNKNOWN -> R.string.ime_voice_error
            },
        )
        return if (state.code.isEmpty()) message else getString(R.string.ime_voice_code, message, state.code)
    }

    private fun onVoiceState(state: VoiceState) {
        when (state) {
            is VoiceState.Error -> flash(voiceErrorText(state), VOICE_NOTICE_MILLIS)
            is VoiceState.Unavailable -> flash(
                when (state.reason) {
                    VoiceUnavailableReason.SENSITIVE_FIELD -> R.string.ime_voice_blocked
                    VoiceUnavailableReason.PERMISSION_MISSING -> R.string.ime_voice_permission
                    VoiceUnavailableReason.NO_RECOGNIZER -> R.string.ime_voice_unavailable
                },
            )
            else -> render(controller.state)
        }
    }

    private companion object {
        const val TAG = "ShuddhaIme"
        const val GLIDE_CANDIDATES = 4
        const val NOTICE_MILLIS = 2_800L

        /** Long enough to read a sentence and its code. */
        const val VOICE_NOTICE_MILLIS = 7_000L
        const val MAX_SNIPPET_CHIPS = 30
        const val SNIPPET_PREVIEW = 24
        const val CHIP_BACK = "back"
        const val CHIP_ADD = "add"
        const val CHIP_SNIPPET = "snippet:"
    }
}
