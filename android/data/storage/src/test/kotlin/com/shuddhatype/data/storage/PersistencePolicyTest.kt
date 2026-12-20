package com.shuddhatype.data.storage

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.suggest.LearningEvent
import org.junit.Test

class PersistencePolicyTest {

    @Test
    fun `text with an address, a link or a code-like number is sensitive`() {
        val sensitive = listOf(
            "ram@example.com", "(ram@example.com)", "see https://example.com", "www.example.com/x",
            "482913", "मेरो नम्बर 9801234567 हो", "९८०१२३४५६७", "98 01 23 45 67", "98-01-23-45", "+977 (98) 01.23.45",
            "4111 1111 1111 1111", "ab12cd34", "2081/05/12",
        )
        for (text in sensitive) assertThat(PersistencePolicy.containsSensitiveToken(text)).isTrue()
    }

    @Test
    fun `ordinary text with small numbers is not sensitive`() {
        val ordinary = listOf(
            "नमस्ते", "वडा नं. 4, काठमाडौं", "घर नं. 12, वडा 5", "कोठा 204", "3 जना, 2 दिन", "Thank you!", "",
        )
        for (text in ordinary) assertThat(PersistencePolicy.containsSensitiveToken(text)).isFalse()
    }

    @Test
    fun `only short lower-case letter runs are phonetic keys`() {
        for (key in listOf("namaste", "c", "dhanyabad")) assertThat(PersistencePolicy.isValidPhoneticKey(key)).isTrue()
        for (key in listOf("", "Namaste", "nam aste", "nam1", "नमस्ते", "a".repeat(49))) {
            assertThat(PersistencePolicy.isValidPhoneticKey(key)).isFalse()
        }
    }

    @Test
    fun `learning steps without a real time are refused`() {
        assertThat(PersistencePolicy.accepts(LearningEvent.WordUsed("नमस्ते", 0))).isFalse()
        assertThat(PersistencePolicy.accepts(LearningEvent.WordUsed("नमस्ते", -5))).isFalse()
        assertThat(PersistencePolicy.accepts(LearningEvent.WordUsed("नमस्ते", 1))).isTrue()
    }

    @Test
    fun `triggers that name a secret are recognised and look-alikes are not`() {
        for (name in listOf("password", "mypassword1", "passcode", "pin", "otp", "mpin", "cvv", "pw", "पासवर्ड")) {
            assertThat(PersistencePolicy.namesASecret(name)).isTrue()
        }
        for (name in listOf("pinterest", "opinion", "spin", "addr", "nam", "pass")) {
            assertThat(PersistencePolicy.namesASecret(name)).isFalse()
        }
    }
}
