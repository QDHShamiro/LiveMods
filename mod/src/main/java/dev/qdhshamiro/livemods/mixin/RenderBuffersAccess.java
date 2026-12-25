package dev.qdhshamiro.livemods.mixin;

//? if >=1.20.3 {
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SectionBufferBuilderPool;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderBuffers.class)
public interface RenderBuffersAccess {
	@Mutable
	@Accessor("sectionBufferPool")
	void livemods$use(SectionBufferBuilderPool pool);
}
//?}
