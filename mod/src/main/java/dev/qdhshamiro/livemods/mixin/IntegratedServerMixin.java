package dev.qdhshamiro.livemods.mixin;

import java.util.function.BooleanSupplier;

import net.minecraft.client.server.IntegratedServer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.MissedStart;

/** The world stands still for a moment while a new mod is not ready for it. */
@Mixin(IntegratedServer.class)
abstract class IntegratedServerMixin {
	@Inject(method = "tickServer", at = @At("HEAD"), cancellable = true)
	private void livemods$wait(BooleanSupplier hasTime, CallbackInfo info) {
		if (!MissedStart.tellNews()) info.cancel();
	}
}
