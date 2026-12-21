package com.shuddhatype.core.translation

import com.google.common.truth.Truth.assertThat
import com.shuddhatype.core.transliteration.RomanToDevanagari
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Test

class TranslationRepositoryTest {

    private class FakeProvider(
        override val id: String,
        private val behaviour: suspend (String) -> String,
    ) : TranslationProvider {
        val calls = mutableListOf<Triple<String, String, String>>()
        override suspend fun translate(text: String, source: String, target: String): String {
            calls += Triple(text, source, target)
            return behaviour(text)
        }
    }

    private class FakeDisk : TranslationDiskCache {
        val map = HashMap<String, String>()
        override suspend fun get(key: String) = map[key]
        override suspend fun put(key: String, value: String) { map[key] = value }
    }

    private var online = true
    private var now = 0L

    private fun repo(vararg providers: TranslationProvider, disk: TranslationDiskCache? = null) = TranslationRepository(
        providers = providers.toList(),
        network = { online },
        romanToDevanagari = RomanToDevanagari(),
        diskCache = disk,
        config = TranslationRepository.Config(timeoutMillis = 1_000, maxChars = 50),
        clock = { now },
    )

    private fun request(text: String, source: SourceLanguage = SourceLanguage.AUTO, target: String = "en") =
        TranslationRequest(text, source, target)

    @Test fun networkResultIsCachedInMemoryAndOnDisk() = runTest {
        val provider = FakeProvider("p") { "My house" }
        val disk = FakeDisk()
        val r = repo(provider, disk = disk)

        val first = r.translate(request("मेरो घर"))
        assertThat(first).isEqualTo(TranslationOutcome.Success("My house", "ne", TranslationOrigin.NETWORK))
        assertThat(r.translate(request("  मेरो   घर "))).isEqualTo(TranslationOutcome.Success("My house", "ne", TranslationOrigin.MEMORY_CACHE))
        assertThat(provider.calls).hasSize(1)
        assertThat(disk.map).containsKey("ne|en|मेरो घर")

        r.clearMemory()
        assertThat((r.translate(request("मेरो घर")) as TranslationOutcome.Success).origin).isEqualTo(TranslationOrigin.DISK_CACHE)
    }

    @Test fun fallsBackToNextProvider() = runTest {
        val limited = FakeProvider("a") { throw TranslationException(TranslationException.Kind.RATE_LIMITED, "429") }
        val backup = FakeProvider("b") { "Good" }
        assertThat(repo(limited, backup).translate(request("राम्रो"))).isEqualTo(TranslationOutcome.Success("Good", "ne", TranslationOrigin.NETWORK))
        assertThat(limited.calls).hasSize(1)
    }

    @Test fun offlineUsesPhrasebookOrReportsOffline() = runTest {
        online = false
        val provider = FakeProvider("p") { "unused" }
        val r = repo(provider)
        assertThat(r.translate(request("नमस्ते।"))).isEqualTo(TranslationOutcome.Success("Hello", "ne", TranslationOrigin.PHRASEBOOK))
        assertThat(r.translate(request("Thank you!", target = "ne"))).isEqualTo(TranslationOutcome.Success("धन्यवाद", "en", TranslationOrigin.PHRASEBOOK))
        assertThat(r.translate(request("मेरो घर"))).isEqualTo(TranslationOutcome.Unavailable(UnavailableReason.OFFLINE))
        assertThat(provider.calls).isEmpty()
    }

    @Test fun slowProviderTimesOut() = runTest {
        val slow = FakeProvider("slow") { delay(5_000); "late" }
        assertThat(repo(slow).translate(request("मेरो घर"))).isEqualTo(TranslationOutcome.Unavailable(UnavailableReason.TIMEOUT))
    }

    @Test fun circuitBreakerPausesThenRetries() = runTest {
        var fail = true
        val flaky = FakeProvider("f") { if (fail) throw TranslationException(TranslationException.Kind.SERVER, "500") else "ok" }
        val r = repo(flaky)
        repeat(3) { i -> assertThat(r.translate(request("शब्द $i"))).isEqualTo(TranslationOutcome.Unavailable(UnavailableReason.FAILED)) }
        assertThat(r.translate(request("शब्द"))).isEqualTo(TranslationOutcome.Unavailable(UnavailableReason.TEMPORARILY_UNAVAILABLE))
        assertThat(flaky.calls).hasSize(3)

        now += 60_000
        fail = false
        assertThat((r.translate(request("शब्द")) as TranslationOutcome.Success).text).isEqualTo("ok")
    }

    @Test fun sensitiveTextNeverLeavesTheDevice() = runTest {
        val provider = FakeProvider("p") { "x" }
        val r = repo(provider)
        assertThat(r.translate(request("mero OTP 482913 ho"))).isEqualTo(TranslationOutcome.Unavailable(UnavailableReason.SENSITIVE))
        assertThat(r.translate(request("mail ram@example.com"))).isEqualTo(TranslationOutcome.Unavailable(UnavailableReason.SENSITIVE))
        assertThat(provider.calls).isEmpty()
    }

    @Test fun romanNepaliIsConvertedBeforeTranslating() = runTest {
        val provider = FakeProvider("p") { "My house" }
        repo(provider).translate(request("mero ghar", SourceLanguage.ROMAN_NEPALI))
        assertThat(provider.calls.single()).isEqualTo(Triple("मेरो घर", "ne", "en"))
    }

    @Test fun validation() = runTest {
        val r = repo(FakeProvider("p") { "x" })
        assertThat(r.translate(request("   "))).isEqualTo(TranslationOutcome.Unavailable(UnavailableReason.EMPTY))
        assertThat(r.translate(request("a".repeat(51)))).isEqualTo(TranslationOutcome.Unavailable(UnavailableReason.TOO_LONG))
        assertThat(r.translate(request("hello there", target = "en"))).isEqualTo(TranslationOutcome.Unavailable(UnavailableReason.SAME_LANGUAGE))
        assertThat(repo().translate(request("मेरो घर"))).isEqualTo(TranslationOutcome.Unavailable(UnavailableReason.NOT_CONFIGURED))
    }
}
