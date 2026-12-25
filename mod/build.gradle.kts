import net.fabricmc.loom.task.RemapJarTask

plugins {
    id("net.fabricmc.fabric-loom-remap") version "1.17.11"
}

base.archivesName = "livemods"
version = "${property("version")}+${property("minecraft_version")}"

val probe = sourceSets.create("probe") {
    compileClasspath += sourceSets.main.get().compileClasspath
}
val late = sourceSets.create("late") {
    compileClasspath += sourceSets.main.get().compileClasspath
}
val gametest = sourceSets.create("gametest") {
    compileClasspath += sourceSets.main.get().run { compileClasspath + output } + probe.output + late.output
}
val gametestMods = configurations.create("gametestMods") {
    isTransitive = false
}

dependencies {
    val apiVersion = property("fabric_api_version") as String
    minecraft("com.mojang:minecraft:${property("minecraft_version")}")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:$apiVersion")
    modCompileOnly(fabricApi.module("fabric-client-gametest-api-v1", apiVersion))
    gametestMods("net.fabricmc.fabric-api:fabric-api:$apiVersion")
    gametestMods(fabricApi.module("fabric-client-gametest-api-v1", apiVersion))
    implementation(project(":engine"))
    include(project(":engine"))
}

java {
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
    options.encoding = "UTF-8"
}

tasks.processResources {
    val values = mapOf("version" to project.version, "minecraft" to project.property("minecraft_version"))
    inputs.properties(values)
    filesMatching("fabric.mod.json") { expand(values) }
}

tasks.jar {
    from(listOf("LICENSE", "COPYING", "ADDITIONAL-TERMS.md").map(rootProject::file)) { into("META-INF/licenses/livemods") }
}

// For the game test LiveMods, the test and the probe are normal mods, so they run next to the original jars of others.
val (probeJar, gametestJar, lateJar) = listOf(probe, gametest, late).map { set ->
    val dev = tasks.register<Jar>(set.getTaskName(null, "devJar")) {
        from(set.output)
        archiveClassifier = "${set.name}-dev"
        destinationDirectory = layout.buildDirectory.dir("devlibs")
    }
    tasks.register<RemapJarTask>(set.getTaskName(null, "remapJar")) {
        inputFile = dev.flatMap { it.archiveFile }
        classpath.from(set.compileClasspath)
        archiveClassifier = set.name
        addNestedDependencies = false
    }
}
val gametestMod = tasks.register<Sync>("gametestMod") {
    description = "Collects everything scripts/gametest.py needs"
    from(tasks.remapJar, probeJar, gametestJar, gametestMods)
    from(lateJar) {
        into("late")
        rename { "livemods-late.jar" }
    }
    into(layout.buildDirectory.dir("gametest"))
}
tasks.assemble { dependsOn(gametestMod) }
