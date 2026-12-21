package com.shuddhatype.app

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Test

/** What the app declares to Android and to the Play Store. */
class AppManifestTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()

    private fun strings(path: String): Map<String, String> =
        Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(File(path).readText()).associate { it.groupValues[1] to it.groupValues[2] }

    @Test
    fun `the app itself asks for no permission`() {
        assertThat(manifest).doesNotContain("<uses-permission")
    }

    @Test
    fun `no manifest in the project mentions a network permission`() {
        val manifests = File("..").walkTopDown()
            .onEnter { it.name != "build" && it.name != ".gradle" }
            .filter { it.name == "AndroidManifest.xml" }
            .toList()
        // The app plus the keyboard, voice, storage, theme and settings modules.
        assertThat(manifests.size).isAtLeast(5)
        manifests.forEach { file ->
            val text = file.readText()
            listOf("android.permission.INTERNET", "ACCESS_NETWORK_STATE", "ACCESS_WIFI_STATE", "CHANGE_NETWORK_STATE").forEach {
                assertWithMessage(file.path).that(text).doesNotContain(it)
            }
        }
    }

    @Test
    fun `backup is switched off`() {
        assertThat(manifest).contains("""android:allowBackup="false"""")
        assertThat(manifest).doesNotContain("""android:allowBackup="true"""")
        assertThat(manifest).contains("""android:dataExtractionRules="@xml/shuddha_data_extraction_rules"""")
        assertThat(manifest).contains("""android:fullBackupContent="@xml/shuddha_backup_rules"""")
    }

    @Test
    fun `only the first screen can be opened by other apps`() {
        val exported = Regex("""android:exported="true"""").findAll(manifest).count()
        assertThat(exported).isEqualTo(1)
        assertThat(manifest).contains("""android:name=".MainActivity"""")
        assertThat(manifest).contains("android.intent.category.LAUNCHER")
    }

    @Test
    fun `the phone settings link to a screen that exists and matches the keyboard module`() {
        val app = File("src/main/res/xml/shuddha_method.xml").readText()
        val keyboard = File("../core/ime/src/main/res/xml/shuddha_method.xml").readText()
        assertThat(app).contains("""android:settingsActivity="com.shuddhatype.app.MainActivity"""")
        assertThat(File("src/main/kotlin/com/shuddhatype/app/MainActivity.kt").exists()).isTrue()
        // Same subtype as the keyboard module's copy, so the keyboard keeps its identity.
        fun subtype(text: String) = Regex("""<subtype.*?/>""", RegexOption.DOT_MATCHES_ALL).find(text)?.value
            ?.replace(Regex("""\s+"""), " ")
        assertThat(subtype(app)).isNotNull()
        assertThat(subtype(app)).isEqualTo(subtype(keyboard))
    }

    @Test
    fun `the launcher icon has every layer`() {
        listOf("ic_launcher", "ic_launcher_round").forEach { name ->
            val icon = File("src/main/res/mipmap-anydpi-v26/$name.xml").readText()
            assertWithMessage(name).that(icon).contains("<background")
            assertWithMessage(name).that(icon).contains("@mipmap/ic_launcher_foreground")
            assertWithMessage(name).that(icon).contains("@mipmap/ic_launcher_monochrome")
        }
        // The artwork is a picture, so each layer comes in every screen density.
        for (density in listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")) {
            for (layer in listOf("ic_launcher_foreground", "ic_launcher_monochrome")) {
                val picture = File("src/main/res/mipmap-$density/$layer.png")
                assertWithMessage(picture.path).that(picture.exists()).isTrue()
                assertWithMessage(picture.path).that(picture.length()).isGreaterThan(500L)
            }
        }
        // The colour behind the artwork is the one it was painted on.
        assertThat(File("src/main/res/values/colors.xml").readText())
            .contains("""<color name="ic_launcher_background">#0D0D0D</color>""")
    }

    @Test
    fun `every message has a Nepali translation and both languages are offered`() {
        val english = strings("src/main/res/values/strings.xml")
        val nepali = strings("src/main/res/values-ne/strings.xml")
        assertThat(nepali.keys).isEqualTo(english.keys)
        nepali.forEach { (name, text) ->
            assertWithMessage(name).that(text.any { it in '\u0900'..'\u097F' }).isTrue()
            assertWithMessage(name).that(Regex("""(?<!\\)'""").containsMatchIn(text)).isFalse()
        }
        val locales = File("src/main/res/xml/locales_config.xml").readText()
        assertThat(locales).contains("""android:name="en"""")
        assertThat(locales).contains("""android:name="ne"""")
    }

    @Test
    fun `the build stops if a network permission ever reaches the packaged app`() {
        val build = File("build.gradle.kts").readText()
        assertThat(build).contains("VerifyOfflineManifest")
        assertThat(build).contains("SingleArtifact.MERGED_MANIFEST")
        assertThat(build).contains("dependsOn(verify)")
    }
}
