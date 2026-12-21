package com.shuddhatype.core.ime.input

import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.TextClassifier
import com.shuddhatype.core.gesture.GlideCandidate
import com.shuddhatype.core.ime.layout.KeyAction
import com.shuddhatype.core.ime.layout.Layer
import com.shuddhatype.core.ime.layout.LayoutRequest
import com.shuddhatype.core.ime.layout.ShiftState
import com.shuddhatype.core.ime.privacy.EnterAction
import com.shuddhatype.core.ime.privacy.FieldKind
import com.shuddhatype.core.ime.privacy.FieldPolicy
import com.shuddhatype.core.nepali.AmountForm
import com.shuddhatype.core.nepali.Amounts
import com.shuddhatype.core.nepali.LetterTemplate
import com.shuddhatype.core.nepali.NepaliDate
import com.shuddhatype.core.nepali.NepaliNumber
import com.shuddhatype.core.nepali.Respect
import com.shuddhatype.core.nepali.RespectFamily
import com.shuddhatype.core.suggest.Shortcut
import com.shuddhatype.core.suggest.Suggestion
import com.shuddhatype.core.suggest.SuggestionEngine
import com.shuddhatype.core.suggest.SuggestionKind
import com.shuddhatype.core.suggest.SuggestionRequest
import com.shuddhatype.core.suggest.SuggestionResult
import com.shuddhatype.core.transliteration.Devanagari
import com.shuddhatype.core.transliteration.PhoneticKey
import com.shuddhatype.core.transliteration.Transliterator
import java.time.LocalDate

/** What the controller needs from the service. All calls happen on the main thread. */
interface ControllerHost {
    fun render(state: KeyboardViewState)

    /**
     * Work out suggestions away from the main thread and hand them to
     * [KeyboardController.onSuggestions]. A newer request replaces an older one.
     */
    fun requestSuggestions(request: SuggestionRequest)

    fun cancelSuggestions()

    /** A word was typed that may be remembered. Only called where the field policy allows it. */
    fun learn(word: String, previous: String?, phoneticKey: String?)

    fun onShortcutUsed(id: Long)

    /** The user changed language with the language key; remember it for next time. */
    fun onLanguageChanged(language: InputLanguage)

    /** The cursor was moved while dictated words were on screen: the dictation must stop. */
    fun onDictationInterrupted() {}

    /** An emoji was picked where remembering it is allowed. */
    fun onEmojiUsed(emoji: String) {}

    /** The letters the ढाँचा key offers, in order: the user's own first, then the built-in ones. */
    fun letters(): List<LetterTemplate> = emptyList()
}

/**
 * The typing rules: what a key press does to the text field. Plain Kotlin with no Android
 * classes, driven entirely through [EditorBridge] and [ControllerHost], so every rule here is
 * unit-tested on the JVM. Main thread only.
 *
 * A word is "composing" while it is being typed. In Roman Nepali the field shows the Devanagari
 * the space bar will commit, so what the user sees is what they get.
 */
class KeyboardController(
    private val editor: EditorBridge,
    private val host: ControllerHost,
    private val engine: SuggestionEngine,
    private val romanToDevanagari: Transliterator,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Today on this phone's own calendar and time zone. */
    private val today: () -> LocalDate = LocalDate::now,
) {
    private var settings = KeyboardSettings()
    private var policy = DEFAULT_POLICY
    private var enter = EnterAction.NEWLINE
    private var language = InputLanguage.NEPALI_ROMAN
    private var layer = Layer.LETTERS
    private var shift = ShiftState.OFF
    private var shiftByUser = false

    /** Keys of the word being typed: Roman letters in Roman Nepali, the letters themselves otherwise. */
    private val composing = StringBuilder()

    /** What the field shows for [composing]. */
    private var shown = ""

    private var request: SuggestionRequest? = null
    private var result = SuggestionResult.EMPTY
    private var resultReady = false

    private var stripSource = StripSource.NONE
    private var stripItems: List<Suggestion> = emptyList()
    private var stripHighlight: Int? = null

    /** What the strip offers while it shows ready-made text instead of words. */
    private var choices: List<Choice> = emptyList()

    /** The verb just written, while the strip offers it at the other levels of respect. */
    private var respect: VerbOnOffer? = null

    /**
     * The figure being typed, exactly as it went into the field: digits of either script and the
     * single spaces between its groups ("5 45 000"). Empty when no figure is being typed.
     */
    private val figure = StringBuilder()

    private var previousWord: String? = null
    private var pendingLearn: PendingLearn? = null
    private var lastCommit: LastCommit? = null

    /** The word being typed sits inside an address, code or other joined-up token. */
    private var wordTainted = false

    /** This word was put back by backspace: commit it exactly as shown. */
    private var keepAsTyped = false

    /** The last space was added by the keyboard after a picked suggestion. */
    private var autoSpace = false
    private var lastSpaceMillis = 0L
    private var periodOnNextSpace = false

    /** A dictation is running: recognised words may arrive. */
    private var dictating = false

    /** The emoji pad is shown in place of the keys. */
    private var emojiOpen = false

    /** The space put in front of the dictated words; decided when the first of them arrives. */
    private var voicePrefix = ""

    /** Dictated words are on screen as composing text. */
    private var voicePreview = false

    private enum class StripSource { NONE, COMPOSING, NEXT_WORD, GLIDE, CHOICES }

    /** A ready-made text on the strip: an amount written out, today's date. */
    private class Choice(
        val label: String,
        /** What goes into the field. */
        val text: String,
        /** The typed figure is taken out first: this is the same figure, written better. */
        val replacesFigure: Boolean = false,
        /** A space goes in front, unless one is there already. */
        val spaceBefore: Boolean = false,
        val spaceAfter: Boolean = false,
    )

    /** A verb in the field that one tap can swap for the same verb at another level of respect. */
    private class VerbOnOffer(
        val family: RespectFamily,
        /** The form that stands in the field now. */
        val word: String,
        /** What was typed right after it: the space or the mark that put it down. */
        val tail: String,
        /** The word is one the keyboard may learn. */
        val learns: Boolean,
        /** The word before it, for learning which words follow which. */
        val before: String?,
        val needsBoundary: Boolean,
    )

    private enum class CommitReason(val mayCorrect: Boolean) {
        SPACE(true),
        SEPARATOR(true),
        ENTER(true),

        /** An emoji follows the word directly. */
        EMOJI(true),

        /** Something else took over (language key, glide, voice): keep the word as shown. */
        INTERRUPT(false),
    }

    private class PendingLearn(
        val word: String,
        val previous: String?,
        val phoneticKey: String?,
        /** Learn only if the next key is a space or the end of a sentence, not more of the same token. */
        val needsBoundary: Boolean,
    )

    private class LastCommit(
        val committed: String,
        val tail: String,
        /** The keys that were typed, to put the word back; null for a glided word. */
        val typed: String?,
        val glide: Boolean,
    )

    val state: KeyboardViewState get() = buildState()

    // ---- Field life cycle ------------------------------------------------------------------

    fun onStartInput(policy: FieldPolicy, enter: EnterAction, settings: KeyboardSettings) {
        settle()
        resetWord()
        this.policy = policy
        this.enter = enter
        this.settings = settings
        language = when {
            policy.latinOnly || policy.startInEnglish -> InputLanguage.ENGLISH
            settings.lastLanguage in settings.languageCycle -> settings.lastLanguage
            else -> settings.languageCycle.first()
        }
        layer = Layer.LETTERS
        shift = ShiftState.OFF
        shiftByUser = false
        previousWord = null
        autoSpace = false
        periodOnNextSpace = false
        dictating = false
        voicePreview = false
        emojiOpen = false
        clearStrip()
        autoShift()
        render()
    }

    fun onFinishInput() {
        settle()
        resetWord()
        clearStrip()
        previousWord = null
        dictating = false
        voicePreview = false
        emojiOpen = false
    }

    /** Settings changed while the keyboard is open. The field's policy is passed in again. */
    fun onSettingsChanged(settings: KeyboardSettings, policy: FieldPolicy) {
        val wasLiteral = this.policy.literal
        this.settings = settings
        this.policy = policy
        if (policy.literal && !wasLiteral) commitWord(CommitReason.INTERRUPT)
        if (!policy.suggestions || (figure.isNotEmpty() && !amountsAllowed())) clearStrip()
        if (!policy.latinOnly && language !in languageCycle()) language = languageCycle().first()
        if (respect != null && !respectAllowed()) clearStrip()
        if (policy.sensitive) emojiOpen = false
        render()
    }

    // ---- Keys ------------------------------------------------------------------------------

    fun onKey(action: KeyAction) {
        when (action) {
            is KeyAction.Input -> editor.batch { onInput(action.text) }
            KeyAction.Space -> editor.batch { onSpace() }
            KeyAction.Backspace -> editor.batch { onBackspace() }
            KeyAction.Enter -> editor.batch { onEnter() }
            KeyAction.Shift -> onShift()
            KeyAction.NextLanguage -> editor.batch { onNextLanguage() }
            KeyAction.Date -> editor.batch { onDateKey() }
            KeyAction.Templates -> editor.batch { onTemplatesKey() }
            // Never where a password, a number or an address is typed: the key is not shown there.
            KeyAction.Emoji -> if (!policy.sensitive) emojiOpen = true
            is KeyAction.ShowLayer -> {
                // Also the way back from the emoji pad.
                emojiOpen = false
                layer = action.layer
                // Caps lock survives a trip to the symbols; the second Devanagari page does not.
                if (layer != Layer.LETTERS && (shift != ShiftState.LOCKED || language == InputLanguage.NEPALI_DEVANAGARI)) {
                    shift = ShiftState.OFF
                    shiftByUser = false
                }
            }
        }
        render()
    }

    private fun onInput(text: String) {
        if (text.isEmpty()) return
        if (policy.literal) {
            editor.commitText(text)
            consumeShift()
            return
        }
        if (isWordInput(text)) onWordInput(text) else onSeparator(text)
    }

    private fun onWordInput(text: String) {
        val afterGlide = lastCommit?.glide == true
        // A glided word gets its own space below, so it stands as a whole word.
        settle(joined = !afterGlide)
        dropChoices()
        if (composing.isEmpty()) {
            if (afterGlide) editor.commitText(" ")
            wordTainted = tokenBeforeCursorIsJoined()
            if (wordTainted) previousWord = null
        }
        composing.append(text)
        autoSpace = false
        periodOnNextSpace = false
        showComposing()
        requestSuggestions()
        consumeShift()
    }

    private fun onSeparator(text: String) {
        val closer = text.all { it in CLOSERS }
        var put: String? = null
        var pending: PendingLearn? = null
        if (composing.isNotEmpty()) {
            commitWord(CommitReason.SEPARATOR, separator = text)
            put = previousWord
            pending = pendingLearn
            editor.commitText(text)
        } else {
            settle(joined = !closer)
            // "word " + "." becomes "word. " when the keyboard itself added that space.
            if (autoSpace && closer && text.length == 1 && editor.textBeforeCursor(1) == " ") {
                editor.deleteBeforeCursor(1)
                editor.commitText("$text ")
            } else {
                editor.commitText(text)
            }
        }
        autoSpace = false
        periodOnNextSpace = false
        previousWord = null
        val digit = text.singleOrNull()?.takeIf { NepaliNumber.latinDigit(it) != null }
        if (digit != null && amountsAllowed()) onDigit(digit) else clearStrip()
        // "गर्यौ?" ends the verb as a space does: its other levels are offered, the mark stays.
        if (put != null && closer) offerRespect(put, text, pending)
        if (language == InputLanguage.NEPALI_DEVANAGARI) consumeShift()
        autoShift()
    }

    private fun onSpace() {
        val now = clock()
        if (policy.literal) {
            editor.commitText(" ")
            return
        }
        if (composing.isEmpty() && figure.isNotEmpty() && figure.last() != ' ' && figureInPlace()) {
            // A space inside a figure does not end it: "5 45 000" is typed as often as "545000".
            settle()
            editor.commitText(" ")
            figure.append(' ')
            lastSpaceMillis = now
            autoSpace = false
            periodOnNextSpace = false
            autoShift()
            return
        }
        var put: String? = null
        if (composing.isNotEmpty()) {
            commitWord(CommitReason.SPACE, separator = " ")
            put = previousWord
            editor.commitText(" ")
            periodOnNextSpace = true
        } else {
            val afterWord = periodOnNextSpace || lastCommit?.glide == true
            settle()
            val quick = now - lastSpaceMillis <= DOUBLE_SPACE_MILLIS
            if (periodOnNextSpace && quick && settings.typing.doubleSpacePeriod && endsWithWordAndSpace()) {
                editor.deleteBeforeCursor(1)
                editor.commitText("${sentenceEnd()} ")
                previousWord = null
                periodOnNextSpace = false
            } else {
                editor.commitText(" ")
                periodOnNextSpace = afterWord && !periodOnNextSpace
            }
        }
        lastSpaceMillis = now
        autoSpace = false
        // After a verb the strip offers its other levels of respect; after any other word, what may follow.
        if (put == null || !offerRespect(put, " ", pendingLearn)) showNextWords()
        autoShift()
    }

    private fun onBackspace() {
        if (policy.literal) {
            editor.sendBackspace()
            return
        }
        periodOnNextSpace = false
        autoSpace = false
        if (composing.isNotEmpty()) {
            settle()
            val cut = Character.charCount(composing.codePointBefore(composing.length))
            composing.setLength(composing.length - cut)
            if (composing.isEmpty()) {
                editor.commitText("")
                resetWord()
                clearStrip()
                autoShift()
            } else {
                showComposing()
                requestSuggestions()
            }
            return
        }
        val last = lastCommit
        if (last != null) {
            lastCommit = null
            pendingLearn = null
            val expected = last.committed + last.tail
            if (editor.textBeforeCursor(expected.length) == expected) {
                editor.deleteBeforeCursor(expected.length)
                clearStrip()
                if (last.typed != null) {
                    // Undo an auto-correction or a shortcut: put back what was typed, and keep it.
                    composing.append(last.typed)
                    keepAsTyped = true
                    wordTainted = tokenBeforeCursorIsJoined()
                    showComposing()
                    requestSuggestions()
                }
                return
            }
        }
        settle()
        if (figureInPlace()) {
            // Inside a figure: one character less, and the shorter amount is offered.
            editor.sendBackspace()
            figure.setLength(figure.length - 1)
            showAmount()
        } else {
            editor.sendBackspace()
            clearStrip()
        }
        autoShift()
    }

    private fun onEnter() {
        if (!policy.literal) {
            commitWord(CommitReason.ENTER, separator = "\n")
            settle()
            previousWord = null
            autoSpace = false
            periodOnNextSpace = false
            clearStrip()
        }
        editor.performEnter(enter)
        autoShift()
    }

    private fun onShift() {
        if (language == InputLanguage.NEPALI_DEVANAGARI && layer == Layer.LETTERS) {
            // ⇧ turns the Devanagari keys over to their second page, which stays until it is
            // tapped again: the letters there are typed in runs, not one at a time.
            shift = if (shift == ShiftState.OFF) ShiftState.LOCKED else ShiftState.OFF
            shiftByUser = shift != ShiftState.OFF
            return
        }
        shift = when (shift) {
            ShiftState.OFF -> ShiftState.ON
            ShiftState.ON -> if (shiftByUser) ShiftState.LOCKED else ShiftState.OFF
            ShiftState.LOCKED -> ShiftState.OFF
        }
        shiftByUser = shift != ShiftState.OFF
    }

    private fun onNextLanguage() {
        if (policy.latinOnly) return
        val cycle = languageCycle()
        commitWord(CommitReason.INTERRUPT)
        settle()
        language = cycle[(cycle.indexOf(language) + 1).mod(cycle.size)]
        layer = Layer.LETTERS
        shift = ShiftState.OFF
        shiftByUser = false
        clearStrip()
        host.onLanguageChanged(language)
        autoShift()
    }

    /** Space bar swipe. The word in progress is finished first so the cursor can leave it. */
    fun onCursorMove(steps: Int) {
        if (steps == 0) return
        commitWord(CommitReason.INTERRUPT)
        settle()
        clearStrip()
        previousWord = null
        editor.moveCursor(steps)
        render()
    }

    // ---- Suggestions -----------------------------------------------------------------------

    /** Result of a [ControllerHost.requestSuggestions]. Late answers for an older word are dropped. */
    fun onSuggestions(request: SuggestionRequest, result: SuggestionResult) {
        if (request != this.request || composing.isEmpty()) return
        this.result = result
        resultReady = true
        applyResult()
        render()
    }

    fun onSuggestionPicked(index: Int) {
        if (stripSource == StripSource.CHOICES) {
            editor.batch { pickChoice(index) }
            render()
            return
        }
        val item = stripItems.getOrNull(index) ?: return
        editor.batch {
            when (stripSource) {
                StripSource.COMPOSING -> pickForComposing(item)
                StripSource.NEXT_WORD -> pickNextWord(item)
                StripSource.GLIDE -> pickGlideAlternative(item)
                StripSource.NONE, StripSource.CHOICES -> Unit
            }
        }
        render()
    }

    private fun pickChoice(index: Int) {
        val choice = choices.getOrNull(index) ?: return
        respect?.let {
            pickRespect(it, choice)
            return
        }
        val typed = figure.toString()
        if (typed.isNotEmpty() && !figureInPlace()) {
            // The figure these words belong to is no longer in front of the cursor.
            clearStrip()
            return
        }
        commitWord(CommitReason.INTERRUPT)
        settle()
        if (choice.replacesFigure) editor.deleteBeforeCursor(typed.length)
        val before = editor.textBeforeCursor(1)
        val gap = if (choice.spaceBefore && before.isNotEmpty() && !before[0].isWhitespace()) " " else ""
        editor.commitText(gap + choice.text + if (choice.spaceAfter) " " else "")
        previousWord = null
        autoSpace = choice.spaceAfter
        periodOnNextSpace = false
        clearStrip()
        autoShift()
    }

    private fun pickForComposing(item: Suggestion) {
        if (composing.isEmpty()) return
        val typed = composing.toString()
        settle()
        val shortcut = item.kind == SuggestionKind.SHORTCUT
        editor.commitText(if (shortcut) item.text else item.text + " ")
        val before = previousWord
        val learns = policy.learning && !wordTainted
        if (shortcut) {
            item.shortcutId?.let(host::onShortcutUsed)
            previousWord = null
        } else {
            learnNow(item.text, phoneticKeyFor(typed))
            previousWord = item.text
        }
        resetWord()
        autoSpace = !shortcut
        periodOnNextSpace = !shortcut
        lastSpaceMillis = clock()
        when {
            shortcut -> clearStrip()
            !offerRespect(item.text, " ", learns, before) -> showNextWords()
        }
        autoShift()
    }

    private fun pickNextWord(item: Suggestion) {
        settle()
        editor.commitText(item.text + " ")
        val before = previousWord
        learnNow(item.text, null)
        previousWord = item.text
        autoSpace = true
        periodOnNextSpace = true
        lastSpaceMillis = clock()
        if (!offerRespect(item.text, " ", policy.learning, before)) showNextWords()
        autoShift()
    }

    private fun pickGlideAlternative(item: Suggestion) {
        val last = lastCommit?.takeIf { it.glide } ?: return
        if (editor.textBeforeCursor(last.committed.length) != last.committed) return
        editor.deleteBeforeCursor(last.committed.length)
        editor.commitText(item.text)
        val before = pendingLearn
        lastCommit = LastCommit(item.text, "", null, glide = true)
        pendingLearn = before?.let { PendingLearn(item.text, it.previous, null, needsBoundary = true) }
        previousWord = item.text
        stripItems = stripItems.filter { it.text != item.text }
        stripHighlight = null
    }

    /** The user tapped one of their saved snippets. Never possible in a secret field. */
    fun onInsertSnippet(shortcut: Shortcut) {
        if (!policy.snippets) return
        editor.batch {
            if (!policy.literal) {
                commitWord(CommitReason.INTERRUPT)
                settle()
            }
            editor.commitText(shortcut.expansion)
        }
        host.onShortcutUsed(shortcut.id)
        previousWord = null
        autoSpace = false
        periodOnNextSpace = false
        clearStrip()
        render()
    }

    // ---- Emoji -----------------------------------------------------------------------------

    /**
     * An emoji picked on the pad. It ends the word being typed the way a space does, so that
     * word is corrected and learned as usual, and it is remembered as recently used unless
     * nothing typed here may be remembered.
     */
    fun onEmoji(emoji: String) {
        if (emoji.isEmpty() || policy.sensitive) return
        editor.batch {
            commitWord(CommitReason.EMOJI)
            settle()
            editor.commitText(emoji)
        }
        previousWord = null
        autoSpace = false
        periodOnNextSpace = false
        clearStrip()
        autoShift()
        if (!policy.privateMode) host.onEmojiUsed(emoji)
        render()
    }

    // ---- Pictures --------------------------------------------------------------------------

    /**
     * Call before a picture (a word sticker) goes into the field. The word being typed is put
     * down first, exactly as it is shown, so the picture never lands in the middle of an
     * unfinished word. Returns false where nothing but plain typing is allowed.
     */
    fun onPictureSending(): Boolean {
        if (policy.sensitive) return false
        editor.batch {
            commitWord(CommitReason.INTERRUPT)
            settle()
        }
        clearStrip()
        render()
        return true
    }

    // ---- Glide typing ----------------------------------------------------------------------

    fun onGlide(candidates: List<GlideCandidate>) {
        if (candidates.isEmpty() || !policy.glide || layer != Layer.LETTERS) return
        editor.batch {
            commitWord(CommitReason.INTERRUPT)
            settle()
            dropChoices()
            val capital = language == InputLanguage.ENGLISH && shift != ShiftState.OFF
            fun cased(word: String) = if (capital) word.replaceFirstChar { it.uppercaseChar() } else word
            val word = cased(candidates.first().output)
            val before = editor.textBeforeCursor(1)
            val gap = if (before.isNotEmpty() && !before[0].isWhitespace() && before[0] !in OPENERS) " " else ""
            editor.commitText(gap + word)
            lastCommit = LastCommit(word, "", null, glide = true)
            if (policy.learning) pendingLearn = PendingLearn(word, previousWord, null, needsBoundary = true)
            previousWord = word
            stripSource = StripSource.GLIDE
            stripItems = candidates.drop(1).take(STRIP_SIZE)
                .map { Suggestion(cased(it.output), SuggestionKind.DICTIONARY, it.score) }
            stripHighlight = null
            autoSpace = false
            periodOnNextSpace = false
            consumeShift()
        }
        render()
    }

    // ---- Voice typing ----------------------------------------------------------------------

    /** Call before the microphone opens. Returns false where the field does not allow dictation. */
    fun onVoiceStarting(): Boolean {
        if (!policy.voice) return false
        editor.batch {
            commitWord(CommitReason.INTERRUPT)
            settle()
        }
        dictating = true
        voicePreview = false
        clearStrip()
        render()
        return true
    }

    /** Words heard so far: shown as unfinished text, replaced by every newer hypothesis. */
    fun onVoicePartial(text: String) {
        if (!dictating || !policy.voice || text.isEmpty()) return
        if (!voicePreview) {
            voicePrefix = spaceBeforeDictation()
            voicePreview = true
        }
        editor.setComposingText(voicePrefix + text)
    }

    fun onVoiceFinal(text: String, learnableWords: List<String>) {
        if (!dictating) return
        dictating = false
        if (!policy.voice || text.isEmpty()) {
            endVoicePreview()
            return
        }
        // Without a preview the cursor may have moved since the microphone opened: look again.
        if (!voicePreview) voicePrefix = spaceBeforeDictation()
        editor.commitText(voicePrefix + text)
        voicePreview = false
        var previous: String? = null
        if (policy.learning) {
            learnableWords.forEach { word ->
                host.learn(word, previous, null)
                previous = word
            }
        }
        previousWord = learnableWords.lastOrNull()
        render()
    }

    /**
     * The dictation is over without a final sentence (stopped, interrupted, or the speech
     * service failed). Words already on screen stay as ordinary text: what the user saw
     * appear is never taken back.
     */
    fun onVoiceEnded() {
        dictating = false
        endVoicePreview()
    }

    private fun endVoicePreview() {
        if (!voicePreview) return
        editor.finishComposing()
        voicePreview = false
    }

    private fun spaceBeforeDictation(): String {
        val before = editor.textBeforeCursor(1)
        return if (before.isNotEmpty() && !before[0].isWhitespace()) " " else ""
    }

    // ---- Cursor moved by the user or the app -----------------------------------------------

    /**
     * From InputMethodService.onUpdateSelection. When the cursor leaves the word being typed
     * (a tap elsewhere, or the app changed the text), the word is left as it stands.
     */
    fun onSelectionChanged(selectionStart: Int, selectionEnd: Int, composingStart: Int, composingEnd: Int) {
        if (figure.isNotEmpty() && !figureInPlace()) {
            // The cursor left the figure: its amount no longer belongs where the cursor is.
            clearStrip()
            render()
        }
        if (respect?.let(::verbInPlace) == false) {
            // The cursor left the verb: a tap must not change a word somewhere else.
            clearStrip()
            render()
        }
        if (composing.isEmpty() && !voicePreview) return
        val hasSpan = composingStart >= 0 && composingEnd >= 0
        if (hasSpan && selectionStart == composingEnd && selectionEnd == composingEnd) return
        if (!hasSpan) {
            // Usually late news about an edit the keyboard made itself. It is a real change only
            // when the word is no longer in front of the cursor (the app cleared the field).
            if (voicePreview || editor.textBeforeCursor(shown.length) == shown) return
        }
        editor.finishComposing()
        // Dictated words cannot follow the cursor (each hypothesis repeats the whole sentence),
        // so a dictation ends here; what was heard stays where it was said.
        val interrupted = dictating && voicePreview
        voicePreview = false
        if (interrupted) dictating = false
        settle()
        resetWord()
        clearStrip()
        previousWord = null
        autoShift()
        render()
        if (interrupted) host.onDictationInterrupted()
    }

    // ---- Word commit -----------------------------------------------------------------------

    private fun commitWord(reason: CommitReason, separator: String = "") {
        if (composing.isEmpty()) return
        val typed = composing.toString()
        var output = shown
        var shortcutId: Long? = null
        if (reason.mayCorrect && policy.suggestions && !keepAsTyped) {
            val current = resultFor(typed)
            val shortcut = if (policy.shortcuts) current.items.firstOrNull { it.kind == SuggestionKind.SHORTCUT } else null
            if (shortcut != null) {
                output = shortcut.text
                shortcutId = shortcut.shortcutId
            } else {
                current.default?.let { output = it.text }
            }
        } else if (reason.mayCorrect) {
            // Word suggestions are off. A shortcut is no suggestion: it is the user's own rule.
            ownShortcut(typed)?.let {
                output = it.expansion
                shortcutId = it.id
            }
        }
        editor.commitText(output)
        shortcutId?.let(host::onShortcutUsed)

        val changed = output != shown
        lastCommit = if (reason == CommitReason.SPACE && changed) LastCommit(output, separator, typed, glide = false) else null
        pendingLearn = null
        if (shortcutId == null && policy.learning && !wordTainted) {
            val spaced = separator.isNotEmpty() && separator.all { it.isWhitespace() }
            val closed = separator.isNotEmpty() && separator.all { it in CLOSERS }
            if (reason != CommitReason.INTERRUPT && (spaced || closed || reason == CommitReason.EMOJI)) {
                pendingLearn = PendingLearn(output, previousWord, phoneticKeyFor(typed), needsBoundary = closed)
            }
        }
        previousWord = if (shortcutId == null && !wordTainted) output else null
        resetWord()
    }

    private fun resultFor(typed: String): SuggestionResult {
        val wanted = buildRequest(typed)
        return if (resultReady && wanted == request) result else engine.suggest(wanted)
    }

    /**
     * Decides the fate of the word committed just before: learn it, unless the key that follows
     * shows it was part of a longer token ("example." followed directly by "com").
     */
    private fun settle(joined: Boolean = false) {
        lastCommit = null
        val pending = pendingLearn ?: return
        pendingLearn = null
        if (pending.needsBoundary && joined) return
        host.learn(pending.word, pending.previous, pending.phoneticKey)
    }

    private fun learnNow(word: String, phoneticKey: String?) {
        if (policy.learning && !wordTainted) host.learn(word, previousWord, phoneticKey)
    }

    private fun phoneticKeyFor(typed: String): String? =
        if (language == InputLanguage.NEPALI_ROMAN) PhoneticKey.fromRoman(typed).takeIf { it.isNotEmpty() } else null

    // ---- Composing text and strip ----------------------------------------------------------

    private fun showComposing() {
        shown = if (language == InputLanguage.NEPALI_ROMAN) romanToDevanagari.transliterate(composing) else composing.toString()
        editor.setComposingText(shown)
    }

    private fun requestSuggestions() {
        resultReady = false
        // With word suggestions off the strip still shows what the space bar is about to write
        // when the letters typed are one of the user's shortcuts.
        val own = if (policy.suggestions) null else ownShortcut(composing.toString())
        if (!policy.suggestions && own == null && language != InputLanguage.NEPALI_ROMAN) {
            request = null
            clearStrip()
            return
        }
        val wanted = buildRequest(composing.toString())
        request = wanted
        stripSource = StripSource.COMPOSING
        if (!policy.suggestions) {
            stripItems = listOfNotNull(own?.let { Suggestion(it.expansion, SuggestionKind.SHORTCUT, Double.MAX_VALUE, it.id) })
            stripHighlight = null
            choices = emptyList()
            return
        }
        host.requestSuggestions(wanted)
    }

    /** The shortcut the typed letters stand for, where shortcuts may expand at all. */
    private fun ownShortcut(typed: String): Shortcut? =
        if (policy.shortcuts && !keepAsTyped) engine.shortcut(typed) else null

    private fun buildRequest(typed: String) = SuggestionRequest(
        composing = typed,
        previousWord = previousWord,
        language = language,
        personalization = policy.learning,
        autoCorrect = policy.autoCorrect && !keepAsTyped,
        shortcuts = policy.shortcuts && !keepAsTyped,
        limit = SUGGESTION_LIMIT,
    )

    private fun applyResult() {
        val default = result.default
        // Roman Nepali shows the word the space bar will commit, not just the letter-by-letter rule.
        if (language == InputLanguage.NEPALI_ROMAN && default != null && default.text != shown) {
            shown = default.text
            editor.setComposingText(shown)
        }
        stripSource = StripSource.COMPOSING
        val items = result.items
        val defaultIndex = result.defaultIndex
        if (items.size <= STRIP_SIZE || defaultIndex == null || defaultIndex < STRIP_SIZE) {
            stripItems = items.take(STRIP_SIZE)
            stripHighlight = defaultIndex?.takeIf { it < stripItems.size }
        } else {
            stripItems = items.take(STRIP_SIZE - 1) + items[defaultIndex]
            stripHighlight = STRIP_SIZE - 1
        }
    }

    private fun showNextWords() {
        val previous = previousWord
        if (previous == null || !policy.suggestions || !settings.typing.nextWordPrediction) {
            clearStrip()
            return
        }
        val next = engine.predictNext(previous, language, policy.learning, STRIP_SIZE)
        if (next.isEmpty()) {
            clearStrip()
        } else {
            stripSource = StripSource.NEXT_WORD
            stripItems = next
            stripHighlight = null
            choices = emptyList()
            respect = null
        }
    }

    private fun clearStrip() {
        figure.setLength(0)
        emptyStrip()
    }

    /** Takes everything off the strip. A figure that is being typed goes on. */
    private fun emptyStrip() {
        stripSource = StripSource.NONE
        stripItems = emptyList()
        stripHighlight = null
        choices = emptyList()
        respect = null
        host.cancelSuggestions()
        request = null
        resultReady = false
    }

    /** What was offered for a figure or a verb is gone once a word is typed after it. */
    private fun dropChoices() {
        figure.setLength(0)
        respect = null
        if (stripSource == StripSource.CHOICES) {
            stripSource = StripSource.NONE
            choices = emptyList()
        }
    }

    // ---- Levels of respect -----------------------------------------------------------------

    /** Offered in ordinary Nepali text only: never where a password, a number or an address is typed. */
    private fun respectAllowed(): Boolean = !policy.sensitive && settings.typing.respectLevels && language.isNepali

    /** [pending] is what the keyboard is about to learn; it says whether [word] may be learned at all. */
    private fun offerRespect(word: String, tail: String, pending: PendingLearn?): Boolean {
        val own = pending?.takeIf { it.word == word }
        return offerRespect(word, tail, learns = own != null, before = own?.previous, needsBoundary = own?.needsBoundary ?: false)
    }

    /**
     * [word] has just been written, followed by [tail]. When it is a verb that is said
     * differently to तँ, तिमी and तपाईं, the other forms take the strip. Nothing in the field
     * changes unless one of them is tapped. Returns false when there is nothing to offer.
     */
    private fun offerRespect(word: String, tail: String, learns: Boolean, before: String?, needsBoundary: Boolean = false): Boolean {
        if (!respectAllowed()) return false
        val family = Respect.read(word) ?: return false
        return showRespect(VerbOnOffer(family, word, tail, learns, before, needsBoundary))
    }

    private fun showRespect(verb: VerbOnOffer): Boolean {
        val offers = verb.family.offers(verb.word)
        if (offers.isEmpty()) return false
        clearStrip()
        stripSource = StripSource.CHOICES
        choices = offers.map { Choice("${it.label}: ${it.text}", it.text) }
        respect = verb
        return true
    }

    /** True while the verb still stands right before the cursor, with what was typed after it. */
    private fun verbInPlace(verb: VerbOnOffer): Boolean {
        val standing = verb.word + verb.tail
        return composing.isEmpty() && editor.textBeforeCursor(standing.length) == standing
    }

    /**
     * Swaps the verb for the form that was tapped. The space or the mark after it stays, and
     * the remaining forms stay on offer, the first one among them: a second tap leads back.
     */
    private fun pickRespect(verb: VerbOnOffer, choice: Choice) {
        if (!verbInPlace(verb)) {
            clearStrip()
            return
        }
        editor.deleteBeforeCursor(verb.word.length + verb.tail.length)
        editor.commitText(choice.text + verb.tail)
        // What is learned is the form the user settled on. The keys typed do not spell it, and
        // backspace no longer has an auto-correction to take back.
        lastCommit = null
        pendingLearn = if (verb.learns) PendingLearn(choice.text, verb.before, null, verb.needsBoundary) else null
        if (previousWord == verb.word) previousWord = choice.text
        showRespect(VerbOnOffer(verb.family, choice.text, verb.tail, verb.learns, verb.before, verb.needsBoundary))
    }

    // ---- Date and letters ------------------------------------------------------------------

    /**
     * The मिति key types nothing by itself: it offers today's date in the four forms papers use,
     * and the user picks one. A ledger wants २०८३/०९/०६ and a letter २०८३ पुस ६; neither is a
     * fair guess for the other.
     */
    private fun onDateKey() {
        if (policy.sensitive) return
        commitWord(CommitReason.INTERRUPT)
        settle()
        clearStrip()
        autoSpace = false
        periodOnNextSpace = false
        val now = today()
        // Null only when the phone's clock is set outside 1918-2043.
        val date = NepaliDate.fromGregorian(now.year, now.monthValue, now.dayOfMonth) ?: return
        stripSource = StripSource.CHOICES
        choices = NepaliDate.formats(date).map { Choice(it, it, spaceAfter = true) }
    }

    /**
     * The ढाँचा key offers the letters by name; picking one writes it into the field whole, with
     * its blanks in square brackets. Nothing is typed by the key itself: which letter is wanted
     * cannot be guessed.
     */
    private fun onTemplatesKey() {
        if (policy.sensitive) return
        commitWord(CommitReason.INTERRUPT)
        settle()
        clearStrip()
        autoSpace = false
        periodOnNextSpace = false
        val letters = host.letters()
        if (letters.isEmpty()) return
        stripSource = StripSource.CHOICES
        choices = letters.map { Choice(it.name, it.body) }
    }

    // ---- Amounts in words ------------------------------------------------------------------

    /** Offered in ordinary text only: never where a password, a number or an address is typed. */
    private fun amountsAllowed(): Boolean = !policy.sensitive && settings.typing.amountInWords

    /** True while the figure still stands right before the cursor, exactly as it was typed. */
    private fun figureInPlace(): Boolean =
        figure.isNotEmpty() && editor.textBeforeCursor(figure.length) == figure.toString()

    /** A digit has just gone into the field: it starts a figure or carries one on. */
    private fun onDigit(typed: Char) {
        val soFar = figure.toString()
        val carriesOn = soFar.isNotEmpty() && editor.textBeforeCursor(soFar.length + 1) == soFar + typed
        if (!carriesOn) {
            figure.setLength(0)
            // A digit added to a number that was already there is not a figure of its own.
            val before = editor.textBeforeCursor(2)
            if (before.length == 2 && NepaliNumber.latinDigit(before[0]) != null) {
                emptyStrip()
                return
            }
        }
        if (figure.length >= MAX_FIGURE) {
            // Far too long for an amount. The digits that follow continue it and start nothing.
            clearStrip()
            return
        }
        figure.append(typed)
        showAmount()
    }

    /**
     * Offers the figure typed so far written out. Nothing is offered for a single digit or for
     * a number that is not an amount (ten digits or more, or padded with a zero).
     */
    private fun showAmount() {
        emptyStrip()
        val offered = Amounts.digitsOf(figure)?.let(Amounts::choices).orEmpty()
        if (offered.isEmpty()) return
        stripSource = StripSource.CHOICES
        choices = offered.map { amount ->
            // The words go after the figure, as on a bill. The regrouped figure takes its place.
            val regrouped = amount.form == AmountForm.NEPALI_FIGURE
            Choice(amount.text, amount.text, replacesFigure = regrouped, spaceBefore = !regrouped, spaceAfter = true)
        }
    }

    private fun resetWord() {
        composing.setLength(0)
        shown = ""
        keepAsTyped = false
        wordTainted = false
        request = null
        resultReady = false
        result = SuggestionResult.EMPTY
    }

    // ---- Small rules -----------------------------------------------------------------------

    private fun isWordInput(text: String): Boolean = when (language) {
        InputLanguage.NEPALI_ROMAN -> text.length == 1 && TextClassifier.isLatinLetter(text[0])
        InputLanguage.ENGLISH ->
            text.length == 1 && (TextClassifier.isLatinLetter(text[0]) || (text[0] == '\'' && composing.isNotEmpty()))
        InputLanguage.NEPALI_DEVANAGARI ->
            text.all(::isDevanagariLetter) ||
                (composing.isNotEmpty() && text.length == 1 && (text[0] == Devanagari.ZWJ || text[0] == Devanagari.ZWNJ))
    }

    private fun isDevanagariLetter(c: Char): Boolean =
        Devanagari.isDevanagari(c) && c != Devanagari.DANDA && c != Devanagari.DOUBLE_DANDA && c !in '\u0966'..'\u096F'

    /** True when the cursor sits right after something that is not a clean start of a word. */
    private fun tokenBeforeCursorIsJoined(): Boolean {
        val token = editor.textBeforeCursor(TOKEN_WINDOW).takeLastWhile { !it.isWhitespace() }
        // A word written right after an emoji is still a word of its own.
        return token.any { it !in OPENERS } && !TextClassifier.isEmoji(token)
    }

    private fun endsWithWordAndSpace(): Boolean {
        val tail = editor.textBeforeCursor(2)
        return tail.length == 2 && tail[1] == ' ' && TextClassifier.isWordChar(tail[0])
    }

    private fun sentenceEnd(): String =
        if (language.isNepali && settings.typing.nepaliPurnaBiram) Devanagari.DANDA.toString() else "."

    private fun consumeShift() {
        if (shift == ShiftState.ON) {
            shift = ShiftState.OFF
            shiftByUser = false
        }
    }

    /** English only: capital letter at the start of a sentence, unless the user set shift. */
    private fun autoShift() {
        if (shift == ShiftState.LOCKED || (shiftByUser && shift == ShiftState.ON)) return
        val wanted = language == InputLanguage.ENGLISH && policy.autoCapitalize && composing.isEmpty() && editor.wantsCapital()
        shift = if (wanted) ShiftState.ON else ShiftState.OFF
        shiftByUser = false
    }

    private fun languageCycle(): List<InputLanguage> {
        val cycle = settings.languageCycle
        return if (language in cycle) cycle else InputLanguage.entries.filter { it in cycle || it == language }
    }

    /**
     * Direct Devanagari types ०-९, and Roman Nepali does when the user asked for it. Fields that
     * are read by machines (addresses, codes, passwords) always get 0-9.
     */
    private fun nepaliDigits(): Boolean =
        !policy.literal && !policy.startInEnglish &&
            (language == InputLanguage.NEPALI_DEVANAGARI || (language.isNepali && settings.typing.nepaliDigits))

    private fun render() = host.render(buildState())

    private fun buildState(): KeyboardViewState {
        val secret = policy.secret
        val layout = LayoutRequest(
            language = language,
            layer = layer,
            shifted = shift != ShiftState.OFF,
            fieldKind = policy.kind,
            numberRow = settings.appearance.showNumberRow || (secret && policy.kind == FieldKind.PASSWORD),
            nepaliDigits = nepaliDigits(),
            purnaBiram = settings.typing.nepaliPurnaBiram,
            languageKey = !policy.latinOnly && languageCycle().size > 1,
            enter = enter,
            documentKeys = !policy.sensitive,
            emojiKey = !policy.sensitive,
        )
        val strip = when {
            secret -> StripState(StripMode.PRIVATE)
            stripSource == StripSource.CHOICES -> StripState(StripMode.CHOICES, choices = choices.map { it.label })
            !policy.suggestions && stripItems.isEmpty() -> StripState(StripMode.QUIET)
            else -> StripState(StripMode.SUGGESTIONS, stripItems, stripHighlight)
        }
        return KeyboardViewState(
            layout = layout,
            shift = shift,
            strip = strip,
            language = language,
            voiceAllowed = policy.voice,
            translationAllowed = policy.translation,
            sensitiveField = policy.sensitive,
            glideAllowed = policy.glide && layer == Layer.LETTERS && language.latinKeys,
            snippetsAllowed = policy.snippets,
            secret = policy.secret,
            privateMode = policy.privateMode,
            emojiPad = emojiOpen,
        )
    }

    companion object {
        const val STRIP_SIZE = 3
        private const val SUGGESTION_LIMIT = 6
        private const val DOUBLE_SPACE_MILLIS = 700L
        private const val TOKEN_WINDOW = 48

        /** Nine digits with a space after each need 18 characters; a longer figure is no amount. */
        private const val MAX_FIGURE = 24

        /** Punctuation that may sit right before a word without making it part of a longer token. */
        private const val OPENERS = "([{\"'\u201C\u2018\u00AB"

        /** Punctuation that ends a word cleanly when a space or the end of the text follows. */
        private const val CLOSERS = ".,!?;:)]}\"'\u0964\u0965\u201D\u2019\u2026\u00BB"

        /** The policy before any field has focus: nothing is suggested, learned or sent anywhere. */
        val DEFAULT_POLICY = FieldPolicy(
            kind = FieldKind.TEXT,
            secret = false,
            privateMode = true,
            literal = true,
            sensitive = true,
            latinOnly = false,
            startInEnglish = false,
            suggestions = false,
            autoCorrect = false,
            learning = false,
            shortcuts = false,
            snippets = false,
            glide = false,
            voice = false,
            translation = false,
            autoCapitalize = false,
        )
    }
}
