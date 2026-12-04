plugins {
    `kotlin-dsl`
}

repositories {
    gradlePluginPortal()
    mavenCentral()
}

dependencies {
    implementation("com.gradleup.shadow:shadow-gradle-plugin:9.6.1")
    implementation("com.diffplug.spotless:spotless-plugin-gradle:8.12.0")
    implementation("com.github.spotbugs.snom:spotbugs-gradle-plugin:6.5.15")
    implementation("net.kyori:indra-git:4.1.0")
    implementation("io.freefair.gradle:lombok-plugin:9.8.3")
    implementation("net.ltgt.errorprone:net.ltgt.errorprone.gradle.plugin:5.2.0")
    implementation("org.openrewrite:plugin:7.39.0")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

kotlin {
    jvmToolchain(17)
}
