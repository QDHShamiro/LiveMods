package dev.qdhshamiro.livemods.mixin;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.MissedCreation;

@Mixin(EntityRendererProvider.Context.class)
public abstract class RendererContextMixin {
	@Inject(method = "<init>", at = @At("RETURN"))
	private void livemods$keep(CallbackInfo info) {
		MissedCreation.drawnWith((EntityRendererProvider.Context) (Object) this);
	}
}
