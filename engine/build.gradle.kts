import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    `java-library`
}

repositories {
    maven("https://maven.fabricmc.net/") { name = "Fabric" }
    mavenCentral()
}

java {
    withSourcesJar()
}

// A tiny game and a few mods, so that the tests run with the real loader and the real Mixin but without Minecraft.
val harness = sourceSets.create("harness")
val game = sourceSets.create("game")
val modA = sourceSets.create("modA")
val modB = sourceSets.create("modB")
val mods = listOf(modA, modB)
// This one is a real jar in the folder for mods of a game of its own.
val modS = sourceSets.create("modS")
val stuckGame = layout.buildDirectory.dir("stuckgame")
val modSJar = tasks.register<Jar>("modSJar") {
    from(modS.output)
    archiveFileName = "mod-s.jar"
    destinationDirectory = stuckGame.map { it.dir("mods") }
}
// These two are not there at the start, the tests add them to the running game.
val modC = sourceSets.create("modC")
val modD = sourceSets.create("modD")
val lateMods = listOf(modC, modD)
// These join as real jars, packed by the tests. They are written against the open classes in "wide", like mods with an
// access widener.
val wide = sourceSets.create("wide")
val live = sourceSets.create("live")
// Before 26.1 the game does not say which variables it has, and Mixin has to find out.
tasks.named<JavaCompile>(game.compileJavaTaskName) { options.debugOptions.debugLevel = "source,lines" }

val loaderVersion = property("loader_version") as String
val loaderLibraries = listOf(
    "net.fabricmc:fabric-loader:$loaderVersion",
    "net.fabricmc:sponge-mixin:${property("mixin_version")}",
    "org.ow2.asm:asm:${property("asm_version")}",
    "org.ow2.asm:asm-analysis:${property("asm_version")}",
    "org.ow2.asm:asm-commons:${property("asm_version")}",
    "org.ow2.asm:asm-tree:${property("asm_version")}",
    "org.ow2.asm:asm-util:${property("asm_version")}",
)
val fabricEvents = "net.fabricmc.fabric-api:fabric-api-base:${property("fabric_base_version")}"
val gson = "com.google.code.gson:gson:2.8.9" // the game brings it, this is the oldest one
val jna = "net.java.dev.jna:jna:5.12.1" // the game brings it too
val mixinExtras = "io.github.llamalad7:mixinextras-fabric:${property("mixinextras_version")}"

dependencies {
    loaderLibraries.forEach {
        compileOnly(it)
        testImplementation(it)
        (mods + modS + lateMods + harness + live).forEach { set -> set.compileOnlyConfigurationName(it) }
    }
    compileOnly(mixinExtras)
    compileOnly(gson)
    testImplementation(gson)
    compileOnly(jna)
    testImplementation(jna)
    wide.compileOnlyConfigurationName(game.output)
    live.compileOnlyConfigurationName(wide.output)
    live.compileOnlyConfigurationName(game.output)
    live.compileOnlyConfigurationName(fabricEvents) { isTransitive = false }
    live.compileOnlyConfigurationName(mixinExtras)
    (mods + modS + lateMods).forEach {
        it.compileOnlyConfigurationName(mixinExtras)
        it.compileOnlyConfigurationName(game.output)
    }
    testImplementation(game.output)
    (mods + lateMods + live).forEach { testCompileOnly(it.output) }
    testImplementation(fabricEvents) { isTransitive = false }
    testRuntimeOnly("com.google.guava:guava:33.3.1-jre")
    testRuntimeOnly("org.slf4j:slf4j-nop:2.0.17")
    testRuntimeOnly(harness.output)
    mods.forEach { testRuntimeOnly(it.output) }
    testRuntimeOnly(files(modSJar))
    testRuntimeOnly(mixinExtras)
    testRuntimeOnly("net.fabricmc:fabric-loader-junit:$loaderVersion")
    testImplementation("org.junit.jupiter:junit-jupiter:5.14.2")
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 17
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-serial,-classfile", "-proc:none"))
}

tasks.processResources {
    val version = project.version.toString()
    inputs.property("version", version)
    filesMatching("fabric.mod.json") { expand("version" to version) }
}

tasks.jar {
    into("META-INF/licenses/livemods") {
        from(listOf("LICENSE", "COPYING", "ADDITIONAL-TERMS.md").map(rootProject::file))
        from(rootProject.file("fonts")) { include("*.txt") }
    }
}

fun paths(vararg sets: SourceSet) = sets.joinToString(File.pathSeparator) { it.output.asPath }

tasks.test {
    useJUnitPlatform()
    // Gradle itself needs a newer Java than the oldest game
    findProperty("test_java")?.let { wanted ->
        javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(wanted.toString()) }
    }
    // A mod that has joined stays in its Java, so every class gets a fresh one.
    setForkEvery(1)
    maxParallelForks = 3
    val groups = (mods + sourceSets.main.get()).map { paths(it) }.plus(modSJar.get().archiveFile.get().asFile.path).joinToString(File.pathSeparator.repeat(2))
    val gamePath = paths(game, sourceSets.test.get())
    val gameDir = layout.buildDirectory.dir("minigame").get().asFile.path
    doFirst { File(gameDir, "mods").mkdirs() } // the loader breaks if two tests create it at the same time
    systemProperty("fabric.classPathGroups", groups)
    systemProperty("fabric.skipMcProvider", "true")
    systemProperty("mini.gamePath", gamePath)
    systemProperty("mini.gameDir", gameDir)
    systemProperty("java.io.tmpdir", temporaryDir) // some files stay locked until the end, so they belong in here
    systemProperty("livemods.trace", "true")
    systemProperty("mini.stuckGame", stuckGame.get().asFile.path)
    systemProperty("mini.modC", paths(modC))
    systemProperty("mini.modD", paths(modD))
    systemProperty("mini.live", live.output.classesDirs.asPath)
    inputs.files((lateMods + live).map { it.output })
    testLogging {
        events("failed")
        exceptionFormat = TestExceptionFormat.FULL
    }
}
