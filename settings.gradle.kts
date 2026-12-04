enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

plugins {
    id("com.gradle.develocity") version "4.6.1"
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "skinsrestorer-parent"

develocity {
    buildScan {
        val isCi = providers.environmentVariable("CI").map { it.isNotEmpty() }.getOrElse(false)
        if (isCi) {
            termsOfUseUrl = "https://gradle.com/help/legal-terms-of-use"
            termsOfUseAgree = "yes"
            tag("CI")
        }
        publishing.onlyIf { isCi }
    }
}

include("test")

listOf("api", "build-data", "scissors", "shared", "bungee").forEach { name ->
    include(":skinsrestorer-$name")
    project(":skinsrestorer-$name").projectDir = file(name)
}
