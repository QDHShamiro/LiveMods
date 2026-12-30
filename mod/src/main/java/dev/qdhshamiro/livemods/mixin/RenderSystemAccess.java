package dev.qdhshamiro.livemods.mixin;

//? if >=26.3 {
/*import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderSystem.class)
public interface RenderSystemAccess {
	@Accessor("currentPipelineCache")
	static PipelineCache livemods$pipelines() {
		throw new AssertionError();
	}
}
*///?}
