package dev.qdhshamiro.livemods.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.CrashReport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.main.GameConfig;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.MissedCreation;
import dev.qdhshamiro.livemods.part.MissedStart;
import dev.qdhshamiro.livemods.restart.GameRestart;
import dev.qdhshamiro.livemods.restart.KeepGoing;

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

	@WrapOperation(method = "run", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runTick(Z)V"))
	private void livemods$keepGoing(Minecraft client, boolean advance, Operation<Void> tick) {
		try {
			tick.call(client, advance);
		} catch (RuntimeException | Error problem) {
			if (!KeepGoing.afterFrame(problem)) throw problem;
		}
	}

	/** A thread that builds chunks has an error, and the game would end in the next frame. */
	@Inject(method = "delayCrash", at = @At("HEAD"), cancellable = true)
	private void livemods$keepGoing(CrashReport report, CallbackInfo info) {
		if (KeepGoing.after(report.getException())) info.cancel();
	}

	/** The player or the game has decided to end. A crash does not come through here. */
	@Inject(method = "stop", at = @At("HEAD"))
	private void livemods$closed(CallbackInfo info) {
		GameRestart.rescue().closed();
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
