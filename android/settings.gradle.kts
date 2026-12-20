// Maven Central is read through Google's GCS mirror of Maven Central (same artifacts as
// mavenCentral()); the Maven Central CDN rate-limits some build networks with HTTP 429.
pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralGcsMirror" }
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralGcsMirror" }
    }
}

rootProject.name = "ShuddhaType"

// Pure Kotlin/JVM engines: no Android dependency, unit-tested on the JVM.
include(":core:common")
include(":core:transliteration")
include(":core:suggest")
include(":core:gesture")
include(":core:translation")

// Android library modules.
include(":core:theme")
include(":core:voice")
include(":data:storage")
include(":core:ime")
include(":feature:settings")

// Planned modules, added as their code lands:
//   Android: :app
