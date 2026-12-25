package dev.qdhshamiro.livemods.part;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import net.fabricmc.fabric.api.client.networking.v1.C2SPlayChannelEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketSender;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.resources.Identifier;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;

/**
 * A mod that goes off in the middle of a game gets told that the player has left the server, and that they have joined
 * when it comes back. That is how mods already clean up and start over, for example to close a microphone.
 */
public final class SessionPart implements SwitchBoard.Part {
	@Override
	public String name() {
		return "session";
	}

	@Override
	public void beforeOff(BitSet gates) {
		Minecraft client = Minecraft.getInstance();
		ClientPacketListener connection = client.getConnection();
		if (connection != null) Listeners.of(ClientPlayConnectionEvents.DISCONNECT, gates).onPlayDisconnect(connection, client);
	}

	@Override
	public void after(BitSet gates, boolean on) {
		Minecraft client = Minecraft.getInstance();
		ClientPacketListener connection = client.getConnection();
		if (!on || connection == null || client.player == null) return;
		PacketSender sender = ClientPlayNetworking.getSender();
		Listeners.of(ClientPlayConnectionEvents.INIT, gates).onPlayInit(connection, client);
		Listeners.of(ClientPlayConnectionEvents.JOIN, gates).onPlayReady(connection, sender, client);
		List<Identifier> channels = new ArrayList<>(ClientPlayNetworking.getSendable());
		if (!channels.isEmpty()) Listeners.of(C2SPlayChannelEvents.REGISTER, gates).onChannelRegister(connection, sender, client, channels);
	}
}
