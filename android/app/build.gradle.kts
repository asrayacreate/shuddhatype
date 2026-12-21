import com.android.build.api.artifact.SingleArtifact
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.shuddhatype.app"

    // Compose is built against Android 37.1, so the app compiles against that platform.
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        // Must be the package name of the Play Store listing. Change it here if the listing differs.
        applicationId = "com.shuddhatype.app"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            // Signing is left to the owner of the upload key; see docs/PLAY_STORE_CHECKLIST.md.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
    }

    androidResources {
        // The app is written in English and Nepali. Without this, the libraries would add
        // their own texts in some eighty other languages and mix them into our screens.
        localeFilters += listOf("en", "ne")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:ime"))
    implementation(project(":data:storage"))
    implementation(project(":feature:settings"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
}

/**
 * The app promises to be an offline keyboard. This check reads the manifest that is actually
 * packaged (the app's own plus everything its libraries add) and stops the build if a network
 * permission has slipped in, or if cloud backup has been switched on.
 */
abstract class VerifyOfflineManifest : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun verify() {
        val text = mergedManifest.get().asFile.readText()
        val asked = Regex("""<uses-permission(?:-sdk-\d+)?\b[^>]*android:name="([^"]+)"""")
            .findAll(text).map { it.groupValues[1] }.toSortedSet()
        val network = asked.filter { it in NETWORK_PERMISSIONS }
        if (network.isNotEmpty()) {
            throw GradleException("The packaged manifest asks for network access: $network. ShuddhaType must stay offline.")
        }
        if (!text.contains("""android:allowBackup="false"""")) {
            throw GradleException("The packaged manifest does not switch backup off (android:allowBackup=\"false\").")
        }
        report.get().asFile.writeText("Permissions in the packaged manifest:\n" + asked.joinToString("\n") + "\n")
    }

    companion object {
        val NETWORK_PERMISSIONS = setOf(
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_WIFI_STATE",
            "android.permission.CHANGE_NETWORK_STATE",
            "android.permission.CHANGE_WIFI_STATE",
        )
    }
}

androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val verify = tasks.register<VerifyOfflineManifest>("verify${name}OfflineManifest") {
            group = "verification"
            description = "Fails if the packaged ${variant.name} manifest asks for network access or allows backup."
            mergedManifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            report.set(layout.buildDirectory.file("reports/offline-manifest/${variant.name}.txt"))
        }
        // Every way of producing something installable runs the check first.
        val packaging = setOf("assemble$name", "bundle$name", "package$name", "install$name")
        tasks.named { it in packaging }.configureEach { dependsOn(verify) }
    }
}
