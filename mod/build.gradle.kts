import net.fabricmc.loom.api.LoomGradleExtensionAPI
import net.fabricmc.loom.api.fabricapi.FabricApiExtension
import net.fabricmc.loom.task.RemapJarTask

plugins {
    java
}

val minecraft = stonecutter.current.version
val javaVersion = when {
    stonecutter.current.parsed >= "26.1" -> 25
    stonecutter.current.parsed >= "1.20.5" -> 21
    else -> 17
}

/** Fabric can test a running client since 1.21.4. */
val isTestable = stonecutter.current.parsed >= "1.21.4"

/** Hooks only some versions of the game need. */
val versionMixins = buildList {
    if (stonecutter.current.parsed < "1.21.10" || stonecutter.current.parsed >= "26.4") add("CommandsMixin")
    if (stonecutter.current.parsed >= "1.19.3") add("FeatureFlagBuilderMixin")
    // Fabric takes keys at any time before that, nothing has to be changed then
    if (stonecutter.current.parsed >= "1.19.4") add("KeyBindingRegistryMixin")
    if (stonecutter.current.parsed >= "1.20") add("CreativeTabsAccess")
    // the next game can load next to this one, 26.3 has no way to hide its window
    if (stonecutter.current.parsed >= "1.20") add("QuickPlayAccess")
    if (stonecutter.current.parsed >= "1.20" && !(stonecutter.current.parsed >= "26.3" && stonecutter.current.parsed < "26.4")) add("WindowMixin")
    if (stonecutter.current.parsed >= "1.20" && stonecutter.current.parsed < "26.3") add("WindowAccess")
    if (stonecutter.current.parsed >= "1.20.3") add("ColorResolverRegistryMixin")
    if (stonecutter.current.parsed >= "1.21.11") add("GameRulesMixin")
    if (stonecutter.current.parsed >= "1.21.11") add("ComponentSerializationMixin")
    if (stonecutter.current.parsed >= "26.4") add("CommandTreesMixin")
    // the game goes on after a frame with an error
    if (stonecutter.current.parsed >= "26.4") add("PreparedFrameMixin")
    if (stonecutter.current.parsed >= "26.4") add("GlStateManagerMixin")
    if (stonecutter.current.parsed >= "26.4") add("ParticleProvidersMixin")
    if (stonecutter.current.parsed >= "1.21.2") add("TagAccess")
    if (stonecutter.current.parsed >= "1.21.2") {
        add("RegistryAccessAccess")
        add("RegistryAliasMixin")
        add("RegistryLoaderMixin")
    }
    // a new mod draws with its own shaders before the next loading screen
    if (stonecutter.current.parsed >= "1.21.2") {
        add("ShaderManagerAccess")
        add("ShadersAccess")
    }
    if (stonecutter.current.parsed >= "26.3") {
        add("PipelineCacheAccess")
        add("RenderSystemAccess")
    }
    if (stonecutter.current.parsed >= "1.21.6") add("RenderPassMixin")
    // a replaced mod gives back the names it has taken
    if (stonecutter.current.parsed >= "1.20.5") add("PayloadTypeRegistryMixin")
    if (stonecutter.current.parsed >= "1.20.5") add("ClientSendMixin")
    // entities from before a mod get room for its values
    if (stonecutter.current.parsed >= "1.20.5") {
        add("ClassTreeIdRegistryMixin")
        add("EntityAccess")
        add("EntityDataAccess")
        add("EntityDataBuilderAccess")
        add("EntityDataBuilderMixin")
    }
    // an open world gets the packets of new mods
    if (stonecutter.current.parsed >= "1.21.5") {
        add("ConnectionAccess")
        add("PacketDecoderAccess")
        add("PacketEncoderAccess")
        add("PacketListAccess")
    }
    if (stonecutter.current.parsed >= "1.21.9") add("KeyCategoryAccess")
    if (stonecutter.current.parsed >= "1.21.9") add("PacketProcessorMixin")
    add(when {
        stonecutter.current.parsed >= "1.20.3" -> "RenderBuffersAccess"
        stonecutter.current.parsed >= "1.20.2" -> "SectionBuffersMixin"
        else -> "ChunkRenderDispatcherMixin"
    })
    if (stonecutter.current.parsed >= "1.21.6") {
        add("HudElementRegistryMixin")
        add("MappableRingBufferMixin")
        add("GlobalSettingsUniformMixin")
        add("HudRootLayerMixin")
        add("HudBarsMixin")
        add("GuiElementRegistryMixin")
    } else if (isTestable) {
        add("HudAccess")
        add("HudLayersMixin")
    }
}

/** Only these parts of Fabric API, every part has to be translated before 26.1 and that takes long. */
val apiParts = buildList {
    addAll(listOf("fabric-api-base", "fabric-command-api-v2", "fabric-lifecycle-events-v1", "fabric-networking-api-v1", "fabric-rendering-v1", "fabric-screen-api-v1"))
    add(if (stonecutter.current.parsed >= "26.1") "fabric-key-mapping-api-v1" else "fabric-key-binding-api-v1")
    if (stonecutter.current.parsed < "1.21.11") add("fabric-resource-loader-v0")
    if (stonecutter.current.parsed >= "1.21.9") add("fabric-resource-loader-v1")
    if (stonecutter.current.parsed >= "1.21.2") add("fabric-registry-sync-v0")
    if (stonecutter.current.parsed >= "26.4") add("fabric-particles-v1")
}

/** The names in the game can be read since 26.1. Before, everything has to be translated. */
val isReadable = stonecutter.current.parsed >= "26.1"
apply(plugin = if (isReadable) "net.fabricmc.fabric-loom" else "net.fabricmc.fabric-loom-remap")
val loom = the<LoomGradleExtensionAPI>()
val fabricApi = the<FabricApiExtension>()

stonecutter {
    replacements {
        string(current.parsed < "1.19.3") {
            replace("unregisteredIntrusiveHolders", "intrusiveHolderCache")
        }
        string(current.parsed < "1.20.3") {
            replace("SystemToast.SystemToastId.", "SystemToast.SystemToastIds.")
        }
        string(current.parsed < "1.20.5") {
            replace("level.chunk.status.ChunkStatus", "level.chunk.ChunkStatus")
        }
        string(current.parsed < "1.21.2") {
            replace("client.getToastManager()", "client.getToasts()")
            replace("minecraft.schedule(", "minecraft.tell(")
            replace("getClient().schedule(", "getClient().tell(")
            replace("client.schedule(", "client.tell(")
            replace("client::schedule", "client::tell")
        }
        string(current.parsed < "1.21.6") {
            replace("getCurrentVersion().id()", "getCurrentVersion().getId()")
            replace("client.renderer.RenderPipelines", "client.renderer.RenderType")
            replace("RenderPipelines.GUI_TEXTURED", "RenderType::guiTextured")
            replace("pose().pushMatrix()", "pose().pushPose()")
            replace("pose().popMatrix()", "pose().popPose()")
            replace("pose().identity()", "pose().setIdentity()")
            replace("scale(pixel, pixel)", "scale(pixel, pixel, 1)")
            replace("scale(scale, scale)", "scale(scale, scale, 1)")
            replace("translate(pixels(x), pixels(baseline))", "translate(pixels(x), pixels(baseline), 0)")
        }
        string(current.parsed < "1.21.9") {
            replace("KeyMapping.Category.MISC", "KeyMapping.CATEGORY_MISC")
        }
        string(current.parsed < "1.21.11") {
            replace("net.minecraft.util.Util", "net.minecraft.Util")
            replace(".hasControlDownWithQuirk()", ".hasControlDown()")
            replace("fabric.impl.resource.ResourceLoaderImpl", "fabric.impl.resource.v1.ResourceLoaderImpl")
            replace("fabric.api.resource.v1.pack.ModPackResources", "fabric.api.resource.ModResourcePack")
            replace("fabric.impl.resource.pack.ModPackResourcesUtil", "fabric.impl.resource.loader.ModResourcePackUtil")
            replace("<ModPackResources>", "<ModResourcePack>")
            replace("instanceof ModPackResources)", "instanceof ModResourcePack)")
            replace("(ModPackResources) ", "(ModResourcePack) ")
            replace("ModPackResourcesUtil.", "ModResourcePackUtil.")
        }
        regex(current.parsed < "1.21.11") {
            replace("\\bIdentifier\\b", "ResourceLocation", "\\bResourceLocation\\b", "Identifier")
        }
        string(current.parsed >= "26.1") {
            replace("ClientCommandManager", "ClientCommands")
            replace("client.keybinding.v1.KeyBindingHelper", "client.keymapping.v1.KeyMappingHelper")
            replace("KeyBindingHelper.registerKeyBinding", "KeyMappingHelper.registerKeyMapping")
            replace("client.keybinding.KeyBindingRegistryImpl", "client.keymapping.KeyMappingRegistryImpl")
            replace("KeyBindingRegistryImpl.", "KeyMappingRegistryImpl.")
            replace("ClientWorldEvents", "ClientLevelEvents")
            replace("ServerWorldEvents", "ServerLevelEvents")
            replace("AFTER_CLIENT_WORLD_CHANGE", "AFTER_CLIENT_LEVEL_CHANGE")
            replace("afterWorldChange", "afterLevelChange")
            replace("onWorldLoad", "onLevelLoad")
            replace("C2SPlayChannelEvents", "ServerboundPlayChannelEvents")
            replace("Screens.getButtons", "Screens.getWidgets")
            replace("graphics.drawString", "graphics.text")
            replace("renderContents", "extractContents")
            replace("renderDefaultSprite", "extractDefaultSprite")
            replace("void render(", "void extractRenderState(")
            replace("renderBackground", "extractBackground")
            replace("renderPanorama", "extractPanorama")
            replace("renderBlurredBackground", "extractBlurredBackground")
            replace("SpecialGuiElementRegistry", "PictureInPictureRendererRegistry")
            replace("client.gui.render.state.pip", "client.renderer.state.gui.pip")
            replace("BlockRenderDispatcher", "BlockStateModelSet")
            replace("LiquidBlockRenderer", "FluidRenderer")
            replace(".render(graphics, tick)", ".extractRenderState(graphics, tick)")
            replace("place.x, place.z", "place.x(), place.z()")
            replace("getPos().toLong()", "getPos().pack()")
            replace("method = \"render\"", "method = \"extractRenderState\"")
            replace("method = \"registerKeyBinding\"", "method = \"registerKeyMapping\"")
            replace("method = \"registerReloader\"", "method = \"registerReloadListener\"")
            replace("PayloadTypeRegistry.playS2C(", "PayloadTypeRegistry.clientboundPlay(")
            replace(".registerReloader(id(", ".registerReloadListener(id(")
            replace("ScreenEvents.beforeRender(", "ScreenEvents.beforeExtract(")
            replace("ScreenEvents.afterRender(", "ScreenEvents.afterExtract(")
        }
        string(current.parsed >= "26.2") {
            replace("client.setScreen(", "client.gui.setScreen(")
            replace("minecraft.setScreen(", "minecraft.gui.setScreen(")
            replace("client.levelRenderer.allChanged", "client.levelExtractor.allChanged")
            replace("client.renderBuffers()", "client.gameRenderer.renderBuffers()")
            replace("client.levelRenderer.setLevel", "client.levelExtractor.setLevel")
            replace("client.levelRenderer.countRenderedSections", "client.levelExtractor.countRenderedSections")
            replace("client.getOverlay()", "client.gui.overlay()")
            replace("method = \"destroy\"", "method = \"exitWorldAndClose\"")
            replace("client.getToastManager()", "client.gui.toastManager()")
            replace("client.screen.onFilesDrop", "client.gui.screen().onFilesDrop")
            replace("client.screen.keyPressed", "client.gui.screen().keyPressed")
        }
        string(current.parsed >= "26.4") {
            replace("commands.SharedSuggestionProvider", "commands.suggestions.SuggestionContext")
            replace("SharedSuggestionProvider.suggest(", "SuggestionContext.suggest(")
            replace("widget.visible", "widget.isVisible()")
            replace("client.renderer.RenderPipelines", "client.gui.GuiPipeline")
            replace("RenderPipelines.GUI_TEXTURED", "GuiPipeline.TEXTURED")
            replace("renderpearl.api.pipeline.ShaderSource", "blaze3d.pipeline.ShaderSource")
        }
        regex(current.parsed >= "26.2") {
            replace("\\b(client|minecraft)\\.screen\\b(?!\\.)", "$1.gui.screen()", "\\b(client|minecraft)\\.gui\\.screen\\(\\)", "$1.screen")
        }
        regex(current.parsed >= "26.1") {
            replace("\\bGuiGraphics\\b", "GuiGraphicsExtractor", "\\bGuiGraphicsExtractor\\b", "GuiGraphics")
        }
    }
}

base.archivesName = "livemods"
version = "${property("version")}+$minecraft"

val probe = sourceSets.create("probe") {
    compileClasspath += sourceSets.main.get().compileClasspath
}
val late = sourceSets.create("late") {
    compileClasspath += sourceSets.main.get().compileClasspath
}
val gametest = sourceSets.create(if (isTestable) "gametest" else "smoketest") {
    compileClasspath += sourceSets.main.get().run { compileClasspath + output } + probe.output + late.output
}
val gametestMods = configurations.create("gametestMods") {
    isTransitive = false
}

dependencies {
    val apiVersion = property("fabric_api_version") as String
    fun mod(configuration: String) = if (isReadable) configuration else "mod" + configuration.replaceFirstChar(Char::uppercase)
    "minecraft"("com.mojang:minecraft:$minecraft")
    if (!isReadable) "mappings"(loom.officialMojangMappings())
    mod("implementation")("net.fabricmc:fabric-loader:${property("loader_version")}")
    apiParts.forEach { mod("implementation")(fabricApi.module(it, apiVersion)) }
    gametestMods("net.fabricmc.fabric-api:fabric-api:$apiVersion")
    if (isTestable) {
        val gametestApi = fabricApi.module("fabric-client-gametest-api-v1", apiVersion)
        mod("compileOnly")(gametestApi)
        gametestMods(gametestApi)
    }
    implementation(project(":engine"))
    "include"(project(":engine"))
}

java {
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.release = javaVersion
    options.encoding = "UTF-8"
}

tasks.withType<ProcessResources>().configureEach {
    val values = mapOf("version" to project.version, "minecraft" to project.property("minecraft_range"), "java" to javaVersion,
        "versionMixins" to versionMixins.joinToString("\", \""))
    inputs.properties(values)
    filesMatching(listOf("fabric.mod.json", "*.mixins.json")) { expand(values) }
}

tasks.jar {
    from(listOf("LICENSE", "COPYING", "ADDITIONAL-TERMS.md").map(rootProject::file)) { into("META-INF/licenses/livemods") }
}

// For the game test LiveMods, the test and the probe are normal mods, so they run next to the original jars of others.
val (probeJar, gametestJar, lateJar) = listOf(probe, gametest, late).map { set ->
    val plain = tasks.register<Jar>(set.getTaskName(null, "plainJar")) {
        from(set.output)
        archiveClassifier = if (isReadable) set.name else "${set.name}-dev"
        destinationDirectory = layout.buildDirectory.dir("devlibs")
    }
    if (isReadable) plain else tasks.register<RemapJarTask>(set.getTaskName(null, "remapJar")) {
        inputFile = plain.flatMap { it.archiveFile }
        classpath.from(set.compileClasspath)
        archiveClassifier = set.name
        addNestedDependencies = false
    }
}
val gametestMod = tasks.register<Sync>("gametestMod") {
    description = "Collects everything scripts/gametest.py needs"
    from(tasks.named(if (isReadable) "jar" else "remapJar"), probeJar, gametestJar, gametestMods)
    from(lateJar) {
        into("late")
        rename { "livemods-late.jar" }
    }
    into(layout.buildDirectory.dir("gametest"))
}
tasks.assemble { dependsOn(gametestMod) }
