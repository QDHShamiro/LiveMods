package dev.qdhshamiro.livemods.mixin;

//? if >=1.20.5 {
import java.util.Map;

import net.fabricmc.fabric.impl.networking.PayloadTypeRegistryImpl;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.qdhshamiro.livemods.part.PacketPart;

@Mixin(value = PayloadTypeRegistryImpl.class, remap = false)
abstract class PayloadTypeRegistryMixin {
	@Shadow
	@Final
	private Map<Identifier, ?> packetTypes;

	@Inject(method = "register", at = @At("RETURN"))
	private void livemods$named(CallbackInfoReturnable<CustomPacketPayload.TypeAndCodec<?, ?>> info) {
		PacketPart.named(packetTypes, info.getReturnValue().type().id());
	}
}
//?}
