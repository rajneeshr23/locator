import java.io.File

fun readDotEnvValue(key: String): String {
    val envFile = File(rootProject.projectDir, "../../.env")
    if (!envFile.exists()) return ""
    return envFile.readLines()
        .asSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") && it.startsWith("$key=") }
        .map { it.substringAfter('=').trim().trim('"', '\'') }
        .firstOrNull { it.isNotEmpty() }
        .orEmpty()
}

val mapboxAccessToken: String = System.getenv("MAPBOX_ACCESS_TOKEN")?.takeIf { it.isNotBlank() }
    ?: readDotEnvValue("MAPBOX_ACCESS_TOKEN")

val mapboxDownloadsToken: String = System.getenv("MAPBOX_DOWNLOADS_TOKEN")?.takeIf { it.isNotBlank() }
    ?: providers.gradleProperty("MAPBOX_DOWNLOADS_TOKEN").orNull?.takeIf { it.isNotBlank() }
    ?: readDotEnvValue("MAPBOX_DOWNLOADS_TOKEN")

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.locator.delivery"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.locator.delivery"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"

        buildConfigField(
            "String",
            "LOCATOR_API_BASE_URL",
            "\"${System.getenv("LOCATOR_API_BASE_URL") ?: "http://10.0.2.2:8000/api/v1"}\""
        )
        buildConfigField(
            "String",
            "MAPBOX_ACCESS_TOKEN",
            "\"$mapboxAccessToken\""
        )
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlinOptions {
        jvmTarget = "21"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-ktx:1.9.1")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    if (mapboxDownloadsToken.isNotBlank()) {
        implementation("com.mapbox.navigationcore:android:3.5.0")
    }

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("io.mockk:mockk:1.13.13")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.json:json:20240303")
    testImplementation("androidx.room:room-testing:2.6.1")
    testImplementation("androidx.work:work-testing:2.9.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.13")
}
