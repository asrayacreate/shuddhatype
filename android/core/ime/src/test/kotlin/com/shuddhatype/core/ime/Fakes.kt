package com.shuddhatype.core.ime

import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.ime.input.ControllerHost
import com.shuddhatype.core.ime.input.EditorBridge
import com.shuddhatype.core.ime.input.KeyboardController
import com.shuddhatype.core.ime.input.KeyboardViewState
import com.shuddhatype.core.ime.layout.KeyAction
import com.shuddhatype.core.ime.privacy.EnterAction
import com.shuddhatype.core.ime.privacy.FieldPolicyEvaluator
import com.shuddhatype.core.suggest.DefaultSuggestionEngine
import com.shuddhatype.core.suggest.LexiconEntry
import com.shuddhatype.core.suggest.LexiconProvider
import com.shuddhatype.core.suggest.Lexicons
import com.shuddhatype.core.suggest.PersonalModel
import com.shuddhatype.core.suggest.Shortcut
import com.shuddhatype.core.suggest.ShortcutIndex
import com.shuddhatype.core.suggest.SuggestionRequest
import com.shuddhatype.core.transliteration.RomanToDevanagari
import com.shuddhatype.core.voice.EditorField

/** A text field in memory that behaves like an Android editor for the calls the keyboard makes. */
class FakeEditor : EditorBridge {
    val text = StringBuilder()
    var cursor = 0
    var composingStart = -1
    var composingEnd = -1
    var capital = false
    val enterActions = ArrayList<EnterAction>()

    val composingText: String get() = if (composingStart >= 0) text.substring(composingStart, composingEnd) else ""

    override fun setComposingText(text: CharSequence) {
        val start = replaceComposing(text)
        if (text.isEmpty()) clearSpan() else {
            composingStart = start
            composingEnd = start + text.length
        }
    }

    override fun commitText(text: CharSequence) {
        replaceComposing(text)
        clearSpan()
    }

    override fun finishComposing() = clearSpan()

    override fun deleteBeforeCursor(length: Int) {
        val from = (cursor - length).coerceAtLeast(0)
        text.delete(from, cursor)
        cursor = from
    }

    override fun sendBackspace() =
        deleteBeforeCursor(com.shuddhatype.core.common.TextClassifier.backspaceLength(text.substring(0, cursor)))

    override fun textBeforeCursor(length: Int): String = text.substring((cursor - length).coerceAtLeast(0), cursor)

    override fun performEnter(action: EnterAction) {
        enterActions += action
        if (action == EnterAction.NEWLINE) commitText("\n")
    }

    override fun wantsCapital(): Boolean = capital

    override fun moveCursor(steps: Int) {
        cursor = (cursor + steps).coerceIn(0, text.length)
    }

    private fun replaceComposing(replacement: CharSequence): Int {
        val start = if (composingStart >= 0) composingStart else cursor
        val end = if (composingStart >= 0) composingEnd else cursor
        text.replace(start, end, replacement.toString())
        cursor = start + replacement.length
        return start
    }

    private fun clearSpan() {
        composingStart = -1
        composingEnd = -1
    }
}

data class Learned(val word: String, val previous: String?, val phoneticKey: String?)

/** Controller wired to a real suggestion engine and personal model, with an in-memory editor. */
class Rig(nowMillis: Long = 1_000_000L) {
    var now = nowMillis

    /** The day the keyboard believes it is: Pus 6 of 2083, a Monday. */
    var today: java.time.LocalDate = java.time.LocalDate.of(2026, 12, 21)
    val editor = FakeEditor()
    val model = PersonalModel(clock = { now })
    val shortcuts = ShortcutIndex()
    val engine = DefaultSuggestionEngine(TestWords.provider, RomanToDevanagari(), model, shortcuts)
    val learned = ArrayList<Learned>()
    val usedShortcuts = ArrayList<Long>()
    val languageChanges = ArrayList<InputLanguage>()
    val requests = ArrayList<SuggestionRequest>()
    var dictationInterruptions = 0

    /** The emoji the keyboard asked to have remembered, oldest first. */
    val usedEmoji = ArrayList<String>()

    /** What the ढाँचा key offers. */
    var letters: List<com.shuddhatype.core.nepali.LetterTemplate> = com.shuddhatype.core.nepali.LetterTemplates.BUILT_IN
    var states = 0
    var lastState: KeyboardViewState? = null

    /** When false, suggestions are held back until [deliver] is called, like a slow background thread. */
    var answerAtOnce = true

    private val host = object : ControllerHost {
        override fun render(state: KeyboardViewState) {
            states++
            lastState = state
        }

        override fun requestSuggestions(request: SuggestionRequest) {
            requests += request
            if (answerAtOnce) controller.onSuggestions(request, engine.suggest(request))
        }

        override fun cancelSuggestions() = Unit

        override fun learn(word: String, previous: String?, phoneticKey: String?) {
            // The real host passes this to LearningRecorder, which applies the same filter.
            if (model.learn(word, previous, phoneticKey).isNotEmpty()) learned += Learned(word, previous, phoneticKey)
        }

        override fun onShortcutUsed(id: Long) {
            usedShortcuts += id
        }

        override fun onLanguageChanged(language: InputLanguage) {
            languageChanges += language
        }

        override fun onDictationInterrupted() {
            dictationInterruptions++
        }

        override fun letters() = letters

        override fun onEmojiUsed(emoji: String) {
            usedEmoji += emoji
        }
    }

    val controller: KeyboardController =
        KeyboardController(editor, host, engine, RomanToDevanagari(), clock = { now }, today = { today })

    val state: KeyboardViewState get() = controller.state
    val text: String get() = editor.text.toString()
    val stripTexts: List<String> get() = state.strip.items.map { it.text }

    /** The ready-made texts on the strip (an amount written out, a date); empty when it shows words. */
    val choices: List<String> get() = state.strip.choices
    val learnedWords: List<String> get() = learned.map { it.word }

    fun start(
        field: EditorField = Fields.TEXT,
        settings: KeyboardSettings = KeyboardSettings(),
        language: InputLanguage = settings.lastLanguage,
    ): Rig {
        val effective = settings.copy(lastLanguage = language, enabledLanguages = settings.enabledLanguages + language)
        controller.onStartInput(FieldPolicyEvaluator.evaluate(field, effective), EnterAction.from(field.imeOptions), effective)
        return this
    }

    fun deliver(request: SuggestionRequest = requests.last()) = controller.onSuggestions(request, engine.suggest(request))

    /** Types each character as its own key; a space is the space bar. */
    fun type(keys: String): Rig {
        keys.forEach { c ->
            when (c) {
                ' ' -> controller.onKey(KeyAction.Space)
                '\n' -> controller.onKey(KeyAction.Enter)
                else -> controller.onKey(KeyAction.Input(c.toString()))
            }
        }
        return this
    }

    fun key(text: String): Rig = apply { controller.onKey(KeyAction.Input(text)) }
    fun space(): Rig = apply { controller.onKey(KeyAction.Space) }
    fun backspace(times: Int = 1): Rig = apply { repeat(times) { controller.onKey(KeyAction.Backspace) } }
    fun enter(): Rig = apply { controller.onKey(KeyAction.Enter) }
    fun emoji(text: String): Rig = apply { controller.onEmoji(text) }
    fun pick(text: String): Rig = apply {
        val index = stripTexts.indexOf(text)
        check(index >= 0) { "\"$text\" is not in the strip: $stripTexts" }
        controller.onSuggestionPicked(index)
    }

    fun pickChoice(text: String): Rig = apply {
        val index = choices.indexOf(text)
        check(index >= 0) { "\"$text\" is not offered: $choices" }
        controller.onSuggestionPicked(index)
    }

    /** Puts the cursor somewhere else and tells the keyboard, as the app does after a tap. */
    fun moveCursorTo(position: Int): Rig = apply {
        editor.cursor = position
        controller.onSelectionChanged(position, position, -1, -1)
    }

    fun addShortcut(id: Long, trigger: String, expansion: String) {
        shortcuts.update(shortcuts.all + Shortcut(id, trigger, expansion))
    }
}

object TestWords {
    private val nepali = Lexicons.nepali(
        listOf(
            LexiconEntry("छ", 1000, listOf("cha", "xa")),
            LexiconEntry("म", 950),
            LexiconEntry("राम्रो", 900, listOf("ramro")),
            LexiconEntry("नेपाल", 850),
            LexiconEntry("नेपाली", 840),
            LexiconEntry("नमस्ते", 800),
            LexiconEntry("घर", 700),
            LexiconEntry("धन्यवाद", 650, listOf("dhanyabad")),
        ),
    )
    private val english = Lexicons.latin(
        listOf(
            LexiconEntry("the", 1000),
            LexiconEntry("is", 950),
            LexiconEntry("this", 900),
            LexiconEntry("hello", 800),
            LexiconEntry("help", 700),
            LexiconEntry("world", 600),
            LexiconEntry("example", 500),
            LexiconEntry("name", 480),
            LexiconEntry("com", 100),
        ),
    )
    val provider = LexiconProvider { language -> if (language == InputLanguage.ENGLISH) english else nepali }
}
