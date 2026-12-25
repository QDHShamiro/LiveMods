package dev.qdhshamiro.livemods.mixin;

//? if >=1.20.2 <1.20.3 {
/*import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// What ChunkRenderDispatcherMixin does, for the one version that has other names and no pool of its own yet.
@Mixin(SectionRenderDispatcher.class)
public abstract class SectionBuffersMixin {
	@Unique
	private static final Queue<SectionBufferBuilderPack> livemods$kept = new ConcurrentLinkedQueue<>();

	@Shadow
	@Final
	private Queue<SectionBufferBuilderPack> freeBuffers;

	// those in use are not in this list
	@Inject(method = "dispose", at = @At(value = "INVOKE", target = "Ljava/util/Queue;clear()V"))
	private void livemods$keep(CallbackInfo info) {
		livemods$kept.addAll(freeBuffers);
	}

	@Redirect(method = "<init>", at = @At(value = "NEW", target = "()Lnet/minecraft/client/renderer/SectionBufferBuilderPack;"))
	private SectionBufferBuilderPack livemods$reuse() {
		SectionBufferBuilderPack kept = livemods$kept.poll();
		return kept != null ? kept : new SectionBufferBuilderPack();
	}
}
*///?}
