package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.9 {
import net.minecraft.network.PacketProcessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.MissedStart;

/** The world takes packets before all other work, so a new mod could get one before it knows the world. */
@Mixin(PacketProcessor.class)
abstract class PacketProcessorMixin {
	@Inject(method = "processQueuedPackets", at = @At("HEAD"), cancellable = true)
	private void livemods$wait(CallbackInfo info) {
		if (!MissedStart.tellNews()) info.cancel();
	}
}
//?}
