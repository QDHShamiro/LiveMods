package dev.qdhshamiro.livemods.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.main.GameConfig;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.MissedCreation;
import dev.qdhshamiro.livemods.restart.GameRestart;

/** Runs before other mods, so that a switched off mod can still save its settings. */
@Mixin(value = Minecraft.class, priority = 500)
abstract class MinecraftMixin {
	/** The game itself throws it away, but mods that come later may ask for it. */
	@Inject(method = "<init>", at = @At("RETURN"))
	private void livemods$keep(GameConfig config, CallbackInfo info) {
		MissedCreation.startedWith(config);
	}

	/** Every frame, also while a world loads or saves. A mod that freezes the game stops these. */
	//? if >=26.1
	//@Inject(method = "renderFrame", at = @At("HEAD"))
	//? else
	@Inject(method = "runTick", at = @At("HEAD"))
	private void livemods$beat(CallbackInfo info) {
		GameRestart.rescue().beat();
	}

	/** The player or the game has decided to end. A crash does not come through here. */
	@Inject(method = "stop", at = @At("HEAD"))
	private void livemods$closed(CallbackInfo info) {
		GameRestart.rescue().closed();
	}

	@Inject(method = "destroy", at = @At("HEAD"))
	private void livemods$end(CallbackInfo info) {
		GameRestart.onStop();
	}
}
