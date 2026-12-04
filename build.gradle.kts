plugins {
    base
    idea
    eclipse
}

tasks.assemble {
    dependsOn(":skinsrestorer-bungee:shadowJar")
}

tasks.named<UpdateDaemonJvm>("updateDaemonJvm") {
    languageVersion = JavaLanguageVersion.of(17)
}

allprojects {
    group = "net.skinsrestorer"
    version = property("maven_version")!!
    description = "Ability to restore/change skins on servers!"

    repositories {
        mavenCentral()
        maven("https://central.sonatype.com/repository/maven-snapshots/") {
            content { includeGroup("org.incendo") }
            mavenContent { snapshotsOnly() }
        }
        maven("https://jitpack.io/") {
            content { includeModule("com.github.SkinsRestorer", "ConfigMe") }
        }
        maven("https://libraries.minecraft.net/") {
            content { includeGroup("com.mojang") }
        }
        maven("https://repo.opencollab.dev/maven-snapshots/") {
            content { includeGroupByRegex("org\\.geysermc\\..*") }
            mavenContent { snapshotsOnly() }
        }
        maven("https://repo.opencollab.dev/maven-releases/") {
            content { includeGroupByRegex("org\\.geysermc\\..*") }
            mavenContent { releasesOnly() }
        }
    }
}
