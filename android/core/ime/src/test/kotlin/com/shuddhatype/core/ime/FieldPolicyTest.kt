package com.shuddhatype.core.ime

import android.view.inputmethod.EditorInfo
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.shuddhatype.core.common.KeyboardSettings
import com.shuddhatype.core.common.TranslationSettings
import com.shuddhatype.core.common.TypingSettings
import com.shuddhatype.core.ime.privacy.EnterAction
import com.shuddhatype.core.ime.privacy.FieldKind
import com.shuddhatype.core.ime.privacy.FieldPolicy
import com.shuddhatype.core.ime.privacy.FieldPolicyEvaluator
import com.shuddhatype.core.voice.EditorField
import org.junit.Test

class FieldPolicyTest {
    /** Every feature the user can switch on is on, so only the field itself can switch one off. */
    private val everythingOn = KeyboardSettings(translation = TranslationSettings(enabled = true, consentGiven = true))

    private fun policy(field: EditorField, settings: KeyboardSettings = everythingOn): FieldPolicy =
        FieldPolicyEvaluator.evaluate(field, settings)

    private fun assertNothingLeaves(field: EditorField) {
        val p = policy(field)
        assertWithMessage("learning in $field").that(p.learning).isFalse()
        assertWithMessage("suggestions in $field").that(p.suggestions).isFalse()
        assertWithMessage("auto-correct in $field").that(p.autoCorrect).isFalse()
        assertWithMessage("shortcuts in $field").that(p.shortcuts).isFalse()
        assertWithMessage("voice in $field").that(p.voice).isFalse()
        assertWithMessage("translation in $field").that(p.translation).isFalse()
        assertWithMessage("glide in $field").that(p.glide).isFalse()
        assertWithMessage("sensitive $field").that(p.sensitive).isTrue()
    }

    @Test
    fun `saved snippets can be tapped in everywhere except secret fields`() {
        Fields.SECRET.forEach { assertWithMessage("$it").that(policy(it).snippets).isFalse() }
        (Fields.ADDRESS + Fields.TEXT + Fields.PHONE + Fields.NUMBER + Fields.PRIVATE_TAB).forEach {
            assertWithMessage("$it").that(policy(it).snippets).isTrue()
        }
        assertThat(policy(Fields.TEXT).sensitive).isFalse()
        assertThat(policy(Fields.PRIVATE_TAB).sensitive).isFalse()
    }

    @Test
    fun `an ordinary text field allows everything the user switched on`() {
        val p = policy(Fields.TEXT)
        assertThat(p.kind).isEqualTo(FieldKind.TEXT)
        assertThat(p.secret).isFalse()
        assertThat(p.literal).isFalse()
        assertThat(p.suggestions).isTrue()
        assertThat(p.autoCorrect).isTrue()
        assertThat(p.learning).isTrue()
        assertThat(p.shortcuts).isTrue()
        assertThat(p.glide).isTrue()
        assertThat(p.voice).isTrue()
        assertThat(p.translation).isTrue()
    }

    @Test
    fun `every kind of password field is secret and switches everything off`() {
        Fields.SECRET.forEach { field ->
            assertWithMessage("secret: $field").that(policy(field).secret).isTrue()
            assertWithMessage("literal: $field").that(policy(field).literal).isTrue()
            assertNothingLeaves(field)
        }
    }

    @Test
    fun `text passwords get plain Latin keys and no language key`() {
        listOf(Fields.PASSWORD, Fields.VISIBLE_PASSWORD, Fields.WEB_PASSWORD).forEach { field ->
            assertThat(policy(field).kind).isEqualTo(FieldKind.PASSWORD)
            assertThat(policy(field).latinOnly).isTrue()
        }
    }

    @Test
    fun `a field whose hint asks for an OTP is secret even though its type is plain text`() {
        assertThat(policy(Fields.OTP_HINT).secret).isTrue()
        assertThat(policy(Fields.NEPALI_PASSWORD_HINT).secret).isTrue()
        assertThat(policy(EditorField(Fields.TEXT.inputType, hintText = "तपाईंको नाम")).secret).isFalse()
    }

    @Test
    fun `an OTP hint is still seen in a private tab and in incognito mode`() {
        val privateOtp = EditorField(Fields.TEXT.inputType, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING, "OTP")
        assertThat(policy(privateOtp).secret).isTrue()
        assertThat(policy(Fields.OTP_HINT, everythingOn.copy(incognito = true)).secret).isTrue()
    }

    @Test
    fun `number phone and date fields type digits only and learn nothing`() {
        Fields.NUMERIC.forEach { field ->
            assertThat(policy(field).literal).isTrue()
            assertThat(policy(field).numeric).isTrue()
            assertNothingLeaves(field)
        }
        assertThat(policy(Fields.NUMBER).kind).isEqualTo(FieldKind.NUMBER)
        assertThat(policy(Fields.PHONE).kind).isEqualTo(FieldKind.PHONE)
        assertThat(policy(Fields.DATETIME).kind).isEqualTo(FieldKind.DATETIME)
        assertThat(policy(Fields.NUMBER_PIN).kind).isEqualTo(FieldKind.NUMBER_PASSWORD)
        assertThat(policy(Fields.NUMBER).secret).isFalse()
    }

    @Test
    fun `e-mail and web address fields start in English and switch everything off`() {
        Fields.ADDRESS.forEach { field ->
            val p = policy(field)
            assertThat(p.startInEnglish).isTrue()
            assertThat(p.secret).isFalse()
            assertThat(p.literal).isFalse()
            assertThat(p.latinOnly).isFalse()
            assertNothingLeaves(field)
        }
        assertThat(policy(Fields.EMAIL).kind).isEqualTo(FieldKind.EMAIL)
        assertThat(policy(Fields.URI).kind).isEqualTo(FieldKind.URI)
    }

    @Test
    fun `a field that asks for no suggestions gets none and is not learned from`() {
        val p = policy(Fields.NO_SUGGESTIONS)
        assertThat(p.suggestions).isFalse()
        assertThat(p.autoCorrect).isFalse()
        assertThat(p.shortcuts).isFalse()
        assertThat(p.learning).isFalse()
        assertThat(p.literal).isFalse()
    }

    @Test
    fun `a private browser tab keeps suggestions but stops learning voice and translation`() {
        val p = policy(Fields.PRIVATE_TAB)
        assertThat(p.privateMode).isTrue()
        assertThat(p.suggestions).isTrue()
        assertThat(p.learning).isFalse()
        assertThat(p.voice).isFalse()
        assertThat(p.translation).isFalse()
    }

    @Test
    fun `incognito mode does the same in every app`() {
        val p = policy(Fields.TEXT, everythingOn.copy(incognito = true))
        assertThat(p.privateMode).isTrue()
        assertThat(p.suggestions).isTrue()
        assertThat(p.learning).isFalse()
        assertThat(p.voice).isFalse()
        assertThat(p.translation).isFalse()
    }

    @Test
    fun `an editor that takes raw keys only gets them untouched`() {
        assertThat(policy(Fields.RAW_KEYS).literal).isTrue()
        assertNothingLeaves(Fields.RAW_KEYS)
    }

    @Test
    fun `the user's own switches are respected in an ordinary field`() {
        val off = everythingOn.copy(
            typing = TypingSettings(
                suggestionsEnabled = false,
                learningEnabled = false,
                shortcutsEnabled = false,
                glideTypingEnabled = false,
                autoCapitalizeEnglish = false,
            ),
            translation = TranslationSettings(enabled = false),
        )
        val p = policy(Fields.TEXT, off)
        assertThat(p.suggestions).isFalse()
        assertThat(p.autoCorrect).isFalse()
        assertThat(p.shortcuts).isFalse()
        assertThat(p.learning).isFalse()
        assertThat(p.glide).isFalse()
        assertThat(p.translation).isFalse()
        assertThat(p.autoCapitalize).isFalse()
        assertThat(p.voice).isTrue()
    }

    @Test
    fun `shortcuts have their own switch and do not need word suggestions`() {
        val noSuggestions = everythingOn.copy(typing = TypingSettings(suggestionsEnabled = false))
        val p = policy(Fields.TEXT, noSuggestions)
        assertThat(p.suggestions).isFalse()
        assertThat(p.autoCorrect).isFalse()
        assertThat(p.shortcuts).isTrue()

        val noShortcuts = everythingOn.copy(typing = TypingSettings(shortcutsEnabled = false))
        assertThat(policy(Fields.TEXT, noShortcuts).shortcuts).isFalse()
        assertThat(policy(Fields.TEXT, noShortcuts).suggestions).isTrue()
        // Tapping a saved snippet in is switched off with them.
        assertThat(policy(Fields.TEXT, noShortcuts).snippets).isFalse()
    }

    @Test
    fun `a field that asks for Latin letters starts in English and is typed exactly`() {
        val p = policy(Fields.LATIN_WANTED)
        assertThat(p.startInEnglish).isTrue()
        assertThat(p.latinOnly).isFalse()
        assertThat(p.autoCorrect).isFalse()
        assertThat(p.shortcuts).isFalse()
        assertThat(p.learning).isFalse()
        // It is still an ordinary field: nothing about it is secret.
        assertThat(p.secret).isFalse()
        assertThat(p.sensitive).isFalse()
        assertThat(p.literal).isFalse()
        assertThat(p.snippets).isTrue()
        // An ordinary field does not start in English.
        assertThat(policy(Fields.TEXT).startInEnglish).isFalse()
    }

    @Test
    fun `no setting can switch a feature on in a secret field`() {
        val p = policy(Fields.PASSWORD, everythingOn)
        assertThat(listOf(p.suggestions, p.autoCorrect, p.learning, p.shortcuts, p.glide, p.voice, p.translation, p.autoCapitalize))
            .doesNotContain(true)
    }

    @Test
    fun `the enter key follows the action the field asks for`() {
        assertThat(EnterAction.from(EditorInfo.IME_ACTION_SEARCH)).isEqualTo(EnterAction.SEARCH)
        assertThat(EnterAction.from(EditorInfo.IME_ACTION_SEND)).isEqualTo(EnterAction.SEND)
        assertThat(EnterAction.from(EditorInfo.IME_ACTION_GO)).isEqualTo(EnterAction.GO)
        assertThat(EnterAction.from(EditorInfo.IME_ACTION_NEXT)).isEqualTo(EnterAction.NEXT)
        assertThat(EnterAction.from(EditorInfo.IME_ACTION_DONE)).isEqualTo(EnterAction.DONE)
        assertThat(EnterAction.from(EditorInfo.IME_ACTION_NONE)).isEqualTo(EnterAction.NEWLINE)
        assertThat(EnterAction.from(EditorInfo.IME_ACTION_UNSPECIFIED)).isEqualTo(EnterAction.NEWLINE)
        assertThat(EnterAction.from(EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION))
            .isEqualTo(EnterAction.NEWLINE)
    }
}
