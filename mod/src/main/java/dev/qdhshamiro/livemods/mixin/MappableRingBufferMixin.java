package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.6 {
import net.minecraft.client.renderer.MappableRingBuffer;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if <26.3 {
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuFence;
//?} else {
/*import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.GpuFence;
*///?}

/** A mod can change how many buffers take turns. Those from before the mod, or from before it was off, keep their number. */
@Mixin(MappableRingBuffer.class)
abstract class MappableRingBufferMixin {
	@Shadow
	@Final
	private GpuBuffer[] buffers;
	@Shadow
	@Final
	private GpuFence[] fences;
	@Shadow
	private int current;

	@Inject(method = "rotate", at = @At("TAIL"))
	private void livemods$stayInside(CallbackInfo info) {
		if (current >= buffers.length) current = 0;
	}

	@Inject(method = "close", at = @At("HEAD"), cancellable = true)
	private void livemods$closeAll(CallbackInfo info) {
		for (GpuBuffer buffer : buffers) buffer.close();
		for (GpuFence fence : fences) {
			if (fence != null) fence.close();
		}
		info.cancel();
	}
}
//?}
