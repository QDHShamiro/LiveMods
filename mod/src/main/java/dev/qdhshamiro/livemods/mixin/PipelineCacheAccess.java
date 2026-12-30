package dev.qdhshamiro.livemods.mixin;

//? if >=26.3 {
/*import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.renderpearl.api.pipeline.ShaderSource;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

// What is drawn for the first time gets its shaders from here.
@Mixin(PipelineCache.class)
public interface PipelineCacheAccess {
	@Mutable
	@Accessor("shaderSource")
	void livemods$use(ShaderSource shaders);
}
*///?}
