plugins {
    id("sr.base-logic")
}

dependencies {
    api(projects.skinsrestorerBuildData)
    api(projects.skinsrestorerApi)
    implementation(projects.skinsrestorerScissors)

    api(libs.gson)
    implementation(libs.httpclient5)
    implementation(libs.mariadb.java.client) {
        exclude("com.github.waffle", "waffle-jna")
    }
    implementation(libs.postgresql)
    implementation(libs.hikari.cp)

    api(libs.configme)
    api(libs.injector) {
        exclude("javax.annotation")
    }

    api(libs.cloud.annotations)
    annotationProcessor(libs.cloud.annotations)
    implementation(libs.cloud.processors.requirements)
    implementation(libs.cloud.processors.cooldown)
    implementation(libs.cloud.brigadier)
    compileOnly(libs.brigadier)
    implementation(libs.cloud.translations.core)
    implementation(libs.cloud.minecraft.extras)
    implementation(libs.cloud.translations.minecraft.extras)
    api(libs.reflect)

    implementation(libs.bstats.base) {
        isTransitive = false
    }

    compileOnly(libs.floodgate.api) {
        exclude("org.geysermc.geyser", "common")
    }

    api(libs.bundles.adventure.shared)
}

// Keep the Crowdin sources in sync with upstream, but point packaged update notices at this distribution.
tasks.processResources {
    filteringCharset = "UTF-8"
    filesMatching("locales/*.json") {
        filter { line ->
            if ("\"skinsrestorer.outdated\"" in line) {
                line.replace("https://modrinth.com/plugin/skinsrestorer", "https://github.com/YanYuTingTeam/SkinsRestorer/releases")
                    .replace("Modrinth", "GitHub")
            } else line
        }
    }
}
