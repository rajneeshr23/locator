import java.io.File

fun readDotEnvValue(rootEnvFile: File, key: String): String {
    if (!rootEnvFile.exists()) return ""
    return rootEnvFile.readLines()
        .asSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") && it.startsWith("$key=") }
        .map { it.substringAfter('=').trim().trim('"', '\'') }
        .firstOrNull { it.isNotEmpty() }
        .orEmpty()
}

val mapboxDownloadsToken: String = System.getenv("MAPBOX_DOWNLOADS_TOKEN")
    ?.takeIf { it.isNotBlank() }
    ?: providers.gradleProperty("MAPBOX_DOWNLOADS_TOKEN").orNull?.takeIf { it.isNotBlank() }
    ?: readDotEnvValue(File(settingsDir, "../../.env"), "MAPBOX_DOWNLOADS_TOKEN")

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        if (mapboxDownloadsToken.isNotBlank()) {
            maven {
                url = uri("https://api.mapbox.com/downloads/v2/releases/maven")
                authentication {
                    create<BasicAuthentication>("basic")
                }
                credentials {
                    username = "mapbox"
                    password = mapboxDownloadsToken
                }
            }
        }
    }
}

rootProject.name = "locator-delivery-app"
include(":app")
