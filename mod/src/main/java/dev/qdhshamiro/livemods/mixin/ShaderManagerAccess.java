package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.2 {
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.server.packs.resources.ResourceManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
//?}
//? if >=26.3 {
/*
// Reads the shaders of all packs as they are now.
@Mixin(ShaderManager.class)
public interface ShaderManagerAccess {
	@Invoker("loadConfigs")
	static ShaderManager.Configs livemods$read(ResourceManager files) {
		throw new AssertionError();
	}
}
*///?} else if >=1.21.2 {
import net.minecraft.util.profiling.ProfilerFiller;

/** Reads the shaders of all packs as they are now. */
@Mixin(ShaderManager.class)
public interface ShaderManagerAccess {
	@Invoker("prepare")
	ShaderManager.Configs livemods$read(ResourceManager files, ProfilerFiller profiler);
}
//?}
