plugins {
    `java-library`
    alias(libs.plugins.spring.dependency.management)
}

dependencyManagement {
    imports {
        mavenBom("org.springframework.boot:spring-boot-dependencies:${libs.versions.springBoot.get()}")
    }
}

dependencies {
    api(libs.spring.boot.starter.web)
    api(libs.spring.boot.starter.validation)
    api("com.fasterxml.jackson.datatype:jackson-datatype-jsr310")
    api("io.micrometer:micrometer-registry-prometheus")

    compileOnly(libs.spring.boot.starter.security)
    compileOnly(libs.spring.boot.starter.oauth2.resource.server)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.security)
    testImplementation(libs.spring.boot.starter.oauth2.resource.server)
    testRuntimeOnly(libs.junit.platform.launcher)
}
