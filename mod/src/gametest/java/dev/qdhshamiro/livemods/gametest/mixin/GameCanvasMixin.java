package dev.qdhshamiro.livemods.gametest.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.engine.menu.Font;
import dev.qdhshamiro.livemods.gametest.Shown;

@Mixin(targets = "dev.qdhshamiro.livemods.menu.GameCanvas", remap = false)
abstract class GameCanvasMixin {
	@Shadow
	public abstract int scale();

	@Inject(method = "begin", at = @At("HEAD"))
	private void livemods$clear(CallbackInfo info) {
		Shown.clear();
	}

	@Inject(method = "text", at = @At("HEAD"))
	private void livemods$add(Font font, String text, float x, float baseline, int color, CallbackInfo info) {
		Shown.add(text, x, baseline, scale());
	}
}
