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

// A tiny game and two mods, so that the tests run with the real loader and the real Mixin but without Minecraft.
val harness = sourceSets.create("harness")
val game = sourceSets.create("game")
val modA = sourceSets.create("modA")
val modB = sourceSets.create("modB")
val mods = listOf(modA, modB)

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
val gson = "com.google.code.gson:gson:2.10.1" // the game brings it, this is the oldest one
val mixinExtras = "io.github.llamalad7:mixinextras-fabric:${property("mixinextras_version")}"

dependencies {
    loaderLibraries.forEach {
        compileOnly(it)
        testImplementation(it)
        (mods + harness).forEach { set -> set.compileOnlyConfigurationName(it) }
    }
    compileOnly(mixinExtras)
    compileOnly(gson)
    testImplementation(gson)
    mods.forEach {
        it.compileOnlyConfigurationName(mixinExtras)
        it.compileOnlyConfigurationName(game.output)
    }
    testImplementation(game.output)
    mods.forEach { testCompileOnly(it.output) }
    testImplementation(fabricEvents) { isTransitive = false }
    testRuntimeOnly("com.google.guava:guava:33.3.1-jre")
    testRuntimeOnly("org.slf4j:slf4j-nop:2.0.17")
    testRuntimeOnly(harness.output)
    mods.forEach { testRuntimeOnly(it.output) }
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

fun paths(vararg sets: SourceSet) = sets.joinToString(File.pathSeparator) { it.output.asPath }

tasks.test {
    useJUnitPlatform()
    val groups = (mods + sourceSets.main.get()).joinToString(File.pathSeparator.repeat(2)) { paths(it) }
    val gamePath = paths(game, sourceSets.test.get())
    val gameDir = layout.buildDirectory.dir("minigame").get().asFile.path
    systemProperty("fabric.classPathGroups", groups)
    systemProperty("fabric.skipMcProvider", "true")
    systemProperty("mini.gamePath", gamePath)
    systemProperty("mini.gameDir", gameDir)
    systemProperty("livemods.trace", "true")
    testLogging {
        events("failed")
        exceptionFormat = TestExceptionFormat.FULL
    }
}
