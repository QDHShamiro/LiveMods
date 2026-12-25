package dev.qdhshamiro.livemods.mixin;

//? if <1.21.10 {
/*import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.CommandPart;

@Mixin(ClientPacketListener.class)
abstract class CommandsMixin implements CommandPart.Received {
	@Unique
	private ClientboundCommandsPacket livemods$commands;

	@Override
	public ClientboundCommandsPacket livemods$commands() {
		return livemods$commands;
	}

	@Inject(method = "handleCommands", at = @At("RETURN"))
	private void livemods$received(ClientboundCommandsPacket packet, CallbackInfo info) {
		livemods$commands = packet;
	}
}
*///?}
