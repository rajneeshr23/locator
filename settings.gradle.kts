pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
    }
}

rootProject.name = "locator"

// Modules are registered here incrementally as each phase is implemented.
// Example upcoming modules:
// include(":shared:common-java")
// include(":services:identity-service")
