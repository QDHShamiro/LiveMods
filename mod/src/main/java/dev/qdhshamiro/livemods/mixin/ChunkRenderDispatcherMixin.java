package dev.qdhshamiro.livemods.mixin;

//? if <1.20.2 {
/*import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.client.renderer.ChunkBufferBuilderPack;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// This game never gives back the memory it builds chunks in, some hundred megabytes each time Sodium goes off. So it is used again.
@Mixin(ChunkRenderDispatcher.class)
public abstract class ChunkRenderDispatcherMixin {
	@Unique
	private static final Queue<ChunkBufferBuilderPack> livemods$kept = new ConcurrentLinkedQueue<>();

	@Shadow
	@Final
	private Queue<ChunkBufferBuilderPack> freeBuffers;

	// those in use are not in this list
	@Inject(method = "dispose", at = @At(value = "INVOKE", target = "Ljava/util/Queue;clear()V"))
	private void livemods$keep(CallbackInfo info) {
		livemods$kept.addAll(freeBuffers);
	}

	@Redirect(method = "<init>", at = @At(value = "NEW", target = "()Lnet/minecraft/client/renderer/ChunkBufferBuilderPack;"))
	private ChunkBufferBuilderPack livemods$reuse() {
		ChunkBufferBuilderPack kept = livemods$kept.poll();
		return kept != null ? kept : new ChunkBufferBuilderPack();
	}
}
*///?}
