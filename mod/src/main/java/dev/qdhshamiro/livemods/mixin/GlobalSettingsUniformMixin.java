package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.6 {
import net.minecraft.client.renderer.GlobalSettingsUniform;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if <26.3 {
import com.mojang.blaze3d.buffers.GpuBuffer;
//?} else {
/*import com.mojang.renderpearl.api.buffers.GpuBuffer;
*///?}
import com.mojang.blaze3d.systems.RenderSystem;

/** New mods can tell all shaders more than before, and the buffer for that was made without them. */
@Mixin(GlobalSettingsUniform.class)
abstract class GlobalSettingsUniformMixin {
	@Shadow
	@Final
	public static int UBO_SIZE;
	@Shadow
	@Final
	@Mutable
	private GpuBuffer buffer;

	@Inject(method = "update", at = @At("HEAD"))
	private void livemods$grow(CallbackInfo info) {
		if (buffer.size() >= UBO_SIZE) return;
		GpuBuffer old = buffer;
		buffer = RenderSystem.getDevice().createBuffer(() -> "Global Settings UBO", old.usage(), UBO_SIZE);
		old.close();
	}
}
//?}
