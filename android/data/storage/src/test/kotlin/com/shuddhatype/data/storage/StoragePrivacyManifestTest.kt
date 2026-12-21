package com.shuddhatype.data.storage

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

/**
 * Guards the promises made on the Play Store listing: an offline keyboard with no internet
 * permission whose data is never backed up to the cloud. These read the source files directly.
 */
class StoragePrivacyManifestTest {

    private val projectRoot: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    private val module = File(projectRoot, "data/storage/src/main")

    private fun withoutComments(xml: String) = xml.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")

    @Test
    fun `the storage module asks for no permission and switches backup off`() {
        val manifest = withoutComments(File(module, "AndroidManifest.xml").readText())
        assertThat(manifest).doesNotContain("uses-permission")
        assertThat(manifest).contains("android:allowBackup=\"false\"")
        assertThat(manifest).contains("android:dataExtractionRules=\"@xml/shuddha_data_extraction_rules\"")
        assertThat(manifest).contains("android:fullBackupContent=\"@xml/shuddha_backup_rules\"")
    }

    @Test
    fun `cloud backup and device transfer exclude everything`() {
        val rules = withoutComments(File(module, "res/xml/shuddha_data_extraction_rules.xml").readText())
        val cloud = rules.substringAfter("<cloud-backup>").substringBefore("</cloud-backup>")
        val transfer = rules.substringAfter("<device-transfer>").substringBefore("</device-transfer>")
        val oldBackup = withoutComments(File(module, "res/xml/shuddha_backup_rules.xml").readText())

        for (section in listOf(cloud, transfer, oldBackup)) {
            assertThat(section).doesNotContain("<include")
            for (domain in listOf("root", "file", "database", "sharedpref", "external")) {
                assertThat(section).contains("<exclude domain=\"$domain\" path=\".\" />")
            }
        }
    }

    @Test
    fun `no module of the project asks for the internet permission`() {
        val manifests = projectRoot.walkTopDown()
            .onEnter { it.name != "build" && !it.name.startsWith(".") }
            .filter { it.name == "AndroidManifest.xml" }
            .toList()
        assertThat(manifests).isNotEmpty()
        val request = Regex("""<uses-permission[^>]*android\.permission\.INTERNET""")
        for (manifest in manifests) {
            assertThat(request.containsMatchIn(withoutComments(manifest.readText()))).isFalse()
        }
    }
}
