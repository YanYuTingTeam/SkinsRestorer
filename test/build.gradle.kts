plugins {
    id("sr.base-logic")
}

dependencies {
    testFixturesApi(projects.skinsrestorerShared)

    testImplementation(libs.bstats.base)

    testImplementation(libs.testcontainers)
    testImplementation(libs.testcontainers.mariadb)
    testImplementation(libs.testcontainers.mysql)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.junit.jupiter)

    testRuntimeOnly(libs.postgresql)

    testRuntimeOnly(libs.slf4j.simple)
}

val driverProbe = sourceSets.create("driverProbe")
val packagedPlugin = rootProject.layout.buildDirectory.file("libs/SkinsRestorer.jar")
tasks.test {
    dependsOn(":skinsrestorer-bungee:shadowJar", driverProbe.classesTaskName)
    inputs.file(packagedPlugin)
    inputs.files(driverProbe.output)
    systemProperty("skinsrestorer.packagedPlugin", packagedPlugin.get().asFile.absolutePath)
    systemProperty("skinsrestorer.driverProbeClasspath", driverProbe.output.classesDirs.asPath)
}
