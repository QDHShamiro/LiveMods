package dev.qdhshamiro.livemods.mixin;

//? if >=1.20.5 {
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.PacketPart;
import dev.qdhshamiro.livemods.part.SessionPart;

@Mixin(ClientCommonPacketListenerImpl.class)
abstract class ClientSendMixin {
	@Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true)
	private void livemods$toNobody(Packet<?> packet, CallbackInfo info) {
		if (packet instanceof ServerboundCustomPayloadPacket custom && PacketPart.isForNobody(custom.payload().type().id())) info.cancel();
	}

	@Inject(method = "onDisconnect", at = @At("HEAD"), cancellable = true)
	private void livemods$stay(CallbackInfo info) {
		if (SessionPart.staysInWorld()) info.cancel();
	}
}
//?}
