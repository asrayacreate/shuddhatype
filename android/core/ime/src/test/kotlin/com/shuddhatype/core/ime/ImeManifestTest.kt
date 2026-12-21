package com.shuddhatype.core.ime

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Test

/** The promises the keyboard makes in its manifest: offline, and bound only by the system. */
class ImeManifestTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()

    private fun permissions(text: String): List<String> =
        Regex("""<uses-permission[^>]*android:name="([^"]+)"""").findAll(text).map { it.groupValues[1] }.toList()

    @Test
    fun `the keyboard service can only be bound by the system`() {
        assertThat(manifest).contains("""android:name=".ShuddhaInputMethodService"""")
        assertThat(manifest).contains("""android:permission="android.permission.BIND_INPUT_METHOD"""")
        assertThat(manifest).contains("""<action android:name="android.view.InputMethod" />""")
        assertThat(manifest).contains("""android:resource="@xml/shuddha_method"""")
        assertThat(File("src/main/res/xml/shuddha_method.xml").exists()).isTrue()
    }

    @Test
    fun `the keyboard module asks only for vibration`() {
        assertThat(permissions(manifest)).containsExactly("android.permission.VIBRATE")
    }

    @Test
    fun `no module of the app asks for internet access`() {
        val manifests = File("../..").walkTopDown()
            .onEnter { it.name != "build" && it.name != ".gradle" }
            .filter { it.name == "AndroidManifest.xml" }
            .toList()
        assertThat(manifests.size).isAtLeast(3)
        manifests.forEach { file ->
            val asked = permissions(file.readText())
            assertWithMessage(file.path).that(asked).doesNotContain("android.permission.INTERNET")
            assertWithMessage(file.path).that(asked).doesNotContain("android.permission.ACCESS_NETWORK_STATE")
        }
    }

    @Test
    fun `every message has a Nepali translation`() {
        fun names(path: String) = Regex("""<string name="([^"]+)"(?![^>]*translatable="false")""")
            .findAll(File(path).readText()).map { it.groupValues[1] }.toSet()
        assertThat(names("src/main/res/values-ne/strings.xml")).isEqualTo(names("src/main/res/values/strings.xml"))
    }
}
