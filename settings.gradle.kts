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
include(":services:identity-service")
include(":services:destination-service")
include(":services:delivery-service")
include(":services:geospatial-service")
include(":services:media-service")
include(":services:location-service")
include(":services:navigation-service")
include(":services:handover-service")
include(":services:communication-service")
include(":services:feedback-service")

// Additional microservices and apps are registered incrementally as each phase is implemented.
