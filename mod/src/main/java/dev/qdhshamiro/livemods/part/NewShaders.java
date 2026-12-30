package dev.qdhshamiro.livemods.part;

import java.util.List;
import java.util.regex.Pattern;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManager;
//? if >=1.21.2 {
import net.minecraft.client.renderer.ShaderManager;

import dev.qdhshamiro.livemods.mixin.ShaderManagerAccess;
import dev.qdhshamiro.livemods.mixin.ShadersAccess;
//?}
//? if >=26.3 {
/*import com.mojang.blaze3d.pipeline.PipelineCache;

import dev.qdhshamiro.livemods.mixin.PipelineCacheAccess;
import dev.qdhshamiro.livemods.mixin.RenderSystemAccess;
*///?} else if >=1.21.2 {
import net.minecraft.util.profiling.InactiveProfiler;
//?}

/**
 * The game reads all shaders while it loads and keeps them. A new mod already draws before the next loading screen is
 * there, and without its shaders the picture would fail.
 */
final class NewShaders {
	private static final Pattern FILE = Pattern.compile("[^/]+/(shaders|post_effect)/.*");

	private NewShaders() {
	}

	/** @param added the files of the new mods, like {@code some_mod/shaders/core/glow.fsh} */
	static void read(Minecraft client, ResourceManager files, List<String> added) {
		if (added.stream().noneMatch(file -> FILE.matcher(file).matches())) return;
		//? if >=26.3 {
		/*PipelineCache pipelines = RenderSystemAccess.livemods$pipelines();
		if (pipelines == null) return; // the game loads for the first time and has none yet
		ShaderManager.Configs shaders = ShaderManagerAccess.livemods$read(files);
		((PipelineCacheAccess) pipelines).livemods$use(shaders);
		use(client.getShaderManager(), shaders);
		*///?} else if >=1.21.2 {
		ShaderManager manager = client.getShaderManager();
		use(manager, ((ShaderManagerAccess) manager).livemods$read(files, InactiveProfiler.INSTANCE));
		//?}
	}

	//? if >=1.21.2 {
	/** What the game has built from the old ones stays, it only builds what is new. */
	private static void use(ShaderManager manager, ShaderManager.Configs shaders) {
		for (Object part : Insides.fields(ShaderManager.class, manager)) {
			if (!(part instanceof ShadersAccess kept)) continue;
			ShaderManager.Configs old = kept.livemods$shaders();
			kept.livemods$use(shaders);
			//? if >=26.3
			//old.close();
		}
	}
	//?}
}
