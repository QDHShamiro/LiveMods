package dev.qdhshamiro.livemods.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.main.GameConfig;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.MissedCreation;
import dev.qdhshamiro.livemods.part.MissedStart;
import dev.qdhshamiro.livemods.restart.GameRestart;

/** Runs before other mods, so that a switched off mod can still save its settings. */
@Mixin(value = Minecraft.class, priority = 500)
abstract class MinecraftMixin {
	/** The game itself throws it away, but mods that come later may ask for it. */
	@Inject(method = "<init>", at = @At("RETURN"))
	private void livemods$keep(GameConfig config, CallbackInfo info) {
		MissedCreation.startedWith(config);
	}

	@Inject(method = "runTick", at = @At("RETURN"))
	private void livemods$drawn(boolean isTicking, CallbackInfo info) {
		MissedStart.drawn();
	}

	@Inject(method = "destroy", at = @At("HEAD"))
	private void livemods$end(CallbackInfo info) {
		GameRestart.onStop();
	}
}
