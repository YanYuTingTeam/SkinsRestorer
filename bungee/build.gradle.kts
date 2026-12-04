plugins {
    id("sr.shadow-logic")
}

dependencies {
    implementation(projects.skinsrestorerShared)
    compileOnly(libs.bungeecord.api)
    implementation(libs.bstats.bungeecord)
    implementation(libs.cloud.bungee)
}

tasks.shadowJar {
    archiveFileName.set("SkinsRestorer.jar")
    destinationDirectory.set(rootProject.layout.buildDirectory.dir("libs"))
    from(rootProject.layout.projectDirectory.file("LICENSE"))
    exclude("META-INF/annotations.shadow.kotlin_module")
}
