package com.shuddhatype.core.ime.privacy

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.voice.EditorField
import com.shuddhatype.core.voice.VoiceBlockReason
import com.shuddhatype.core.voice.VoiceGuardDecision
import com.shuddhatype.core.voice.VoicePrivacyGuard

/** What kind of field has focus, as far as the keyboard needs to know. */
enum class FieldKind { TEXT, EMAIL, URI, PASSWORD, NUMBER_PASSWORD, NUMBER, PHONE, DATETIME }

/**
 * Everything the keyboard may and may not do in the focused field. Worked out once, when the
 * field gets focus, from the editor's own description of itself and the user's settings. Every
 * feature asks this object; none decides privacy for itself.
 */
data class FieldPolicy(
    val kind: FieldKind,
    /** Password, PIN or one-time-code field. */
    val secret: Boolean,
    /** Incognito mode, or the app asked for no personalised learning (a private browser tab). */
    val privateMode: Boolean,
    /**
     * Every key goes straight into the field: no word is composed, converted or remembered.
     * True for secret and numeric fields and for editors that accept raw keys only.
     */
    val literal: Boolean,
    /**
     * A secret, numeric or address field. Nothing typed here is suggested, learned, dictated or
     * translated, whatever the user's settings say.
     */
    val sensitive: Boolean,
    /** Only plain Latin keys make sense here (passwords); the language key is hidden. */
    val latinOnly: Boolean,
    /**
     * The field starts in English: e-mail and web addresses, and fields that ask for Latin
     * letters (an account name, a code). The user may still switch.
     */
    val startInEnglish: Boolean,
    val suggestions: Boolean,
    val autoCorrect: Boolean,
    /** Words may be learned, and what was learned may shape the suggestions. */
    val learning: Boolean,
    /**
     * A shortcut typed as a word expands by itself. It is the user's own rule and not a guess,
     * so it does not depend on the word-suggestion setting; a field that wants its text exactly
     * as typed (no suggestions, Latin letters only) is left alone.
     */
    val shortcuts: Boolean,
    /**
     * The user may tap one of their saved snippets to insert it. Allowed everywhere except
     * secret fields: putting your own e-mail address into an e-mail field is the point.
     */
    val snippets: Boolean,
    val glide: Boolean,
    val voice: Boolean,
    val translation: Boolean,
    val autoCapitalize: Boolean,
) {
    val numeric: Boolean
        get() = kind == FieldKind.NUMBER || kind == FieldKind.NUMBER_PASSWORD || kind == FieldKind.PHONE || kind == FieldKind.DATETIME
}

object FieldPolicyEvaluator {

    fun evaluate(field: EditorField, settings: KeyboardSettings): FieldPolicy {
        val inputClass = field.inputType and InputType.TYPE_MASK_CLASS
        val variation = field.inputType and InputType.TYPE_MASK_VARIATION
        val kind = kindOf(inputClass, variation)

        // One definition of "secret" for voice and for typing: the voice guard already knows
        // password types and hints such as "OTP" or "PIN". The hint is checked on its own, so
        // an incognito tab does not hide it.
        val guard = VoicePrivacyGuard.evaluate(field, settings.incognito)
        val hintOnly = VoicePrivacyGuard.evaluate(EditorField(InputType.TYPE_CLASS_TEXT, 0, field.hintText))
        val secretHint = hintOnly == VoiceGuardDecision.Blocked(VoiceBlockReason.SENSITIVE_HINT)
        val secret = kind == FieldKind.PASSWORD || kind == FieldKind.NUMBER_PASSWORD || secretHint
        val numeric = kind == FieldKind.NUMBER || kind == FieldKind.NUMBER_PASSWORD ||
            kind == FieldKind.PHONE || kind == FieldKind.DATETIME
        val rawKeysOnly = field.inputType == InputType.TYPE_NULL
        val address = kind == FieldKind.EMAIL || kind == FieldKind.URI

        val privateMode = settings.incognito ||
            field.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
        val noSuggestionsFlag = inputClass == InputType.TYPE_CLASS_TEXT &&
            field.inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0
        // "This field needs Latin letters": an account name or a code, typed exactly as it is.
        val latinWanted = inputClass == InputType.TYPE_CLASS_TEXT && !secret &&
            field.imeOptions and EditorInfo.IME_FLAG_FORCE_ASCII != 0

        val literal = secret || numeric || rawKeysOnly
        // In these fields nothing is suggested, learned, dictated or translated.
        val quiet = literal || address
        val typing = settings.typing
        val suggestions = !quiet && !noSuggestionsFlag && typing.suggestionsEnabled

        return FieldPolicy(
            kind = kind,
            secret = secret,
            privateMode = privateMode,
            literal = literal,
            sensitive = quiet,
            latinOnly = secret && !numeric,
            startInEnglish = address || latinWanted,
            suggestions = suggestions,
            autoCorrect = suggestions && !latinWanted && typing.autoCorrectEnabled,
            learning = !quiet && !noSuggestionsFlag && !latinWanted && !privateMode && typing.learningEnabled,
            shortcuts = !quiet && !noSuggestionsFlag && !latinWanted && typing.shortcutsEnabled,
            snippets = !secret && typing.shortcutsEnabled,
            glide = !quiet && typing.glideTypingEnabled,
            voice = !quiet && guard is VoiceGuardDecision.Allowed,
            translation = !quiet && !privateMode && settings.translation.enabled,
            autoCapitalize = !quiet && typing.autoCapitalizeEnglish,
        )
    }

    private fun kindOf(inputClass: Int, variation: Int): FieldKind = when (inputClass) {
        InputType.TYPE_CLASS_NUMBER ->
            if (variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD) FieldKind.NUMBER_PASSWORD else FieldKind.NUMBER
        InputType.TYPE_CLASS_PHONE -> FieldKind.PHONE
        InputType.TYPE_CLASS_DATETIME -> FieldKind.DATETIME
        InputType.TYPE_CLASS_TEXT -> when (variation) {
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            -> FieldKind.PASSWORD
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            -> FieldKind.EMAIL
            InputType.TYPE_TEXT_VARIATION_URI -> FieldKind.URI
            else -> FieldKind.TEXT
        }
        else -> FieldKind.TEXT
    }
}

/** What the enter key does in the focused field. */
enum class EnterAction(
    /** The editor action to perform, or null to insert a new line. */
    val imeAction: Int?,
) {
    NEWLINE(null),
    GO(EditorInfo.IME_ACTION_GO),
    SEARCH(EditorInfo.IME_ACTION_SEARCH),
    SEND(EditorInfo.IME_ACTION_SEND),
    NEXT(EditorInfo.IME_ACTION_NEXT),
    DONE(EditorInfo.IME_ACTION_DONE),
    PREVIOUS(EditorInfo.IME_ACTION_PREVIOUS),
    ;

    companion object {
        fun from(imeOptions: Int): EnterAction {
            if (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return NEWLINE
            return when (imeOptions and EditorInfo.IME_MASK_ACTION) {
                EditorInfo.IME_ACTION_GO -> GO
                EditorInfo.IME_ACTION_SEARCH -> SEARCH
                EditorInfo.IME_ACTION_SEND -> SEND
                EditorInfo.IME_ACTION_NEXT -> NEXT
                EditorInfo.IME_ACTION_DONE -> DONE
                EditorInfo.IME_ACTION_PREVIOUS -> PREVIOUS
                else -> NEWLINE
            }
        }
    }
}
