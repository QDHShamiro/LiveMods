package dev.qdhshamiro.livemods.mixin;

//? if <1.21.10 {
/*import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.CommandPart;

@Mixin(ClientPacketListener.class)
abstract class CommandsMixin {
	@Inject(method = "handleCommands", at = @At("RETURN"))
	private void livemods$received(ClientboundCommandsPacket packet, CallbackInfo info) {
		CommandPart.RECEIVED.put(((ClientPacketListener) (Object) this).getConnection(), packet);
	}
}
*///?} else if >=26.4 {
/*import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.CommandPart;

// The list can come before the world now, to another listener of the same connection.
@Mixin(ClientCommonPacketListenerImpl.class)
abstract class CommandsMixin {
	@Shadow
	@Final
	protected Connection connection;

	@Inject(method = "handleCommands", at = @At("RETURN"))
	private void livemods$received(ClientboundCommandsPacket packet, CallbackInfo info) {
		CommandPart.RECEIVED.put(connection, packet);
	}
}
*///?}
