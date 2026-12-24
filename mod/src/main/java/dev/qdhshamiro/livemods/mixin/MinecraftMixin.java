package dev.qdhshamiro.livemods.mixin;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.restart.GameRestart;

/** Runs before other mods, so that a switched off mod can still save its settings. */
@Mixin(value = Minecraft.class, priority = 500)
abstract class MinecraftMixin {
	@Inject(method = "destroy", at = @At("HEAD"))
	private void livemods$end(CallbackInfo info) {
		GameRestart.onStop();
	}
}
