package dev.qdhshamiro.livemods.mixin;

import net.minecraft.client.renderer.texture.TextureAtlas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.MovingPictures;

@Mixin(TextureAtlas.class)
abstract class TextureAtlasMixin {
	@Inject(method = "clearTextureData", at = @At("HEAD"))
	private void livemods$made(CallbackInfo info) {
		MovingPictures.made();
	}

	@Inject(method = "cycleAnimationFrames", at = @At("HEAD"), cancellable = true)
	private void livemods$standStill(CallbackInfo info) {
		if (MovingPictures.areOld()) info.cancel();
	}
}
