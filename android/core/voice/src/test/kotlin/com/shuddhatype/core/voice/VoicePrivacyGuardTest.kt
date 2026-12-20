package com.shuddhatype.core.voice

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class VoicePrivacyGuardTest {

    private fun blocked(reason: VoiceBlockReason) = VoiceGuardDecision.Blocked(reason)

    private fun text(variation: Int = InputType.TYPE_TEXT_VARIATION_NORMAL, flags: Int = 0) =
        EditorField(InputType.TYPE_CLASS_TEXT or variation or flags)

    @Test
    fun `every kind of password field is blocked`() {
        val passwordFields = listOf(
            text(InputType.TYPE_TEXT_VARIATION_PASSWORD),
            text(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD),
            text(InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD),
            EditorField(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD),
        )
        for (field in passwordFields) {
            assertThat(VoicePrivacyGuard.evaluate(field)).isEqualTo(blocked(VoiceBlockReason.PASSWORD_FIELD))
        }
    }

    @Test
    fun `password stays blocked when other flags are set`() {
        val field = text(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
        )
        assertThat(VoicePrivacyGuard.evaluate(field)).isEqualTo(blocked(VoiceBlockReason.PASSWORD_FIELD))
    }

    @Test
    fun `number, phone and date fields are blocked because codes are typed there`() {
        val numericFields = listOf(
            EditorField(InputType.TYPE_CLASS_NUMBER),
            EditorField(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL),
            EditorField(InputType.TYPE_CLASS_PHONE),
            EditorField(InputType.TYPE_CLASS_DATETIME),
        )
        for (field in numericFields) {
            assertThat(VoicePrivacyGuard.evaluate(field)).isEqualTo(blocked(VoiceBlockReason.NUMERIC_FIELD))
        }
    }

    @Test
    fun `fields that ask for no personalised learning are blocked`() {
        val field = EditorField(
            inputType = InputType.TYPE_CLASS_TEXT,
            imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_ACTION_SEARCH,
        )
        assertThat(VoicePrivacyGuard.evaluate(field)).isEqualTo(blocked(VoiceBlockReason.INCOGNITO))
    }

    @Test
    fun `incognito mode blocks an otherwise normal field`() {
        assertThat(VoicePrivacyGuard.evaluate(text(), incognito = true)).isEqualTo(blocked(VoiceBlockReason.INCOGNITO))
    }

    @Test
    fun `hints that name a secret are blocked in English and Nepali`() {
        val hints = listOf(
            "Enter password", "Passcode", "One-time code", "Enter OTP", "PIN", "Card CVV",
            "Verification code", "mPIN", "पासवर्ड लेख्नुहोस्", "ओटीपी", "आफ्नो पिन राख्नुहोस्",
        )
        for (hint in hints) {
            val field = EditorField(InputType.TYPE_CLASS_TEXT, hintText = hint)
            assertThat(VoicePrivacyGuard.evaluate(field)).isEqualTo(blocked(VoiceBlockReason.SENSITIVE_HINT))
        }
    }

    @Test
    fun `ordinary hints that only contain the letters of a secret word are allowed`() {
        val hints = listOf("Shipping address", "Search Pinterest", "Your opinion", "सन्देश लेख्नुहोस्", "", null)
        for (hint in hints) {
            val field = EditorField(InputType.TYPE_CLASS_TEXT, hintText = hint)
            assertThat(VoicePrivacyGuard.evaluate(field)).isEqualTo(VoiceGuardDecision.Allowed)
        }
    }

    @Test
    fun `normal text fields are allowed`() {
        val fields = listOf(
            text(),
            text(InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE, InputType.TYPE_TEXT_FLAG_MULTI_LINE),
            text(InputType.TYPE_TEXT_VARIATION_EMAIL_SUBJECT, InputType.TYPE_TEXT_FLAG_CAP_SENTENCES),
            text(InputType.TYPE_TEXT_VARIATION_PERSON_NAME),
            EditorField(InputType.TYPE_CLASS_TEXT, imeOptions = EditorInfo.IME_ACTION_SEND),
        )
        for (field in fields) {
            assertThat(VoicePrivacyGuard.evaluate(field)).isEqualTo(VoiceGuardDecision.Allowed)
        }
    }

    @Test
    fun `password check wins over the other reasons`() {
        val field = EditorField(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING,
            hintText = "OTP",
        )
        assertThat(VoicePrivacyGuard.evaluate(field, incognito = true)).isEqualTo(blocked(VoiceBlockReason.PASSWORD_FIELD))
    }

    @Test
    fun `dictated codes, e-mail addresses and links are never offered for learning`() {
        val words = VoicePrivacyGuard.learnableWords(
            "मेरो कोड 482913 हो, mail ram@example.com र https://example.com हेर्नुहोस्।",
        )
        assertThat(words).containsExactly("मेरो", "कोड", "हो", "mail", "र", "हेर्नुहोस्").inOrder()
    }

    @Test
    fun `plain sentences keep every word and blank input gives nothing`() {
        assertThat(VoicePrivacyGuard.learnableWords("म भोलि  आउँछु!")).containsExactly("म", "भोलि", "आउँछु").inOrder()
        assertThat(VoicePrivacyGuard.learnableWords("   ")).isEmpty()
    }
}
