package com.shuddhatype.data.storage

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.suggest.LearningEvent
import org.junit.Test

class PersistencePolicyTest {

    @Test
    fun `a text labelled as a password, OTP or PIN is a secret`() {
        val secrets = listOf(
            "OTP 482913", "otp: 12", "PIN 1234", "pin=ab", "password: hunter", "My Password = x", "pw: abc",
            "cvv 482 1", "पासवर्ड: गोप्य", "पिन 4821", "ओटीपी ४८२९१३",
        )
        for (text in secrets) assertThat(PersistencePolicy.isLabelledSecret(text)).isTrue()
    }

    @Test
    fun `practical details and ordinary sentences are not secrets`() {
        val ordinary = listOf(
            "ram@example.com", "https://example.com", "9801234567", "+977 98-01-23-45-67", "काठमाडौं 44600",
            "2081/05/12", "बिहान 10:30 बजे", "नमस्ते", "वडा नं. 4, काठमाडौं",
            // The label alone, without a value or a code, is just a word in a sentence.
            "आफ्नो पासवर्ड कसैलाई नदिनुहोस्", "Never share your OTP", "Shipping address", "Pinterest 2024", "",
        )
        for (text in ordinary) assertThat(PersistencePolicy.isLabelledSecret(text)).isFalse()
    }

    @Test
    fun `auto-learning stays strict about e-mail, links and numbers`() {
        val never = listOf("ram@example.com", "https://example.com", "www.example.com", "482913", "9801234567", "2081", "ab12cd34")
        for (word in never) {
            assertThat(PersistencePolicy.isLearnableWord(word)).isFalse()
            assertThat(PersistencePolicy.accepts(LearningEvent.WordUsed(word, 10))).isFalse()
            assertThat(PersistencePolicy.accepts(LearningEvent.BigramUsed("मेरो", word, 10))).isFalse()
            assertThat(PersistencePolicy.accepts(LearningEvent.RomanChosen("namaste", word, 10))).isFalse()
        }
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
