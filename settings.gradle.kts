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

include(":shared:protobuf")
include(":shared:common-java")

// Microservices and apps are registered incrementally as each phase is implemented.
// Example upcoming modules:
// include(":services:identity-service")
