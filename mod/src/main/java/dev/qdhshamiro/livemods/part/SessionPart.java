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

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.gate.Gates;

/**
 * A mod that goes off in the middle of a game gets told that the player has left the server, and that they have joined
 * when it comes back. That is how mods already clean up and start over, for example to close a microphone.
 */
public final class SessionPart implements SwitchBoard.Part {
	private static final Logger LOG = LogUtils.getLogger();

	/** The new mod that hears right now that the player has joined, or -1. */
	private static int joining = -1;

	/**
	 * Some mods ask the server at the login whether it has them, too, and end the game if they got no answer. There was no
	 * login for a new mod, and a world of the player always has the same mods.
	 */
	public static boolean staysInWorld() {
		Minecraft client = Minecraft.getInstance();
		if (joining < 0 || !client.isSameThread() || !client.hasSingleplayerServer()) return false;
		LOG.info("{} wanted to leave the world, because it was not there at the login", Gates.nameOf(joining));
		return true;
	}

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
		gates.stream().forEach(mod -> joined(client, connection, sender, mod));
		List<Identifier> channels = new ArrayList<>(ClientPlayNetworking.getSendable());
		if (!channels.isEmpty()) Listeners.of(C2SPlayChannelEvents.REGISTER, gates).onChannelRegister(connection, sender, client, channels);
	}

	/** Some mods get ready with a hook in the first tick, and this one is not over yet. */
	private static void joined(Minecraft client, ClientPacketListener connection, PacketSender sender, int mod) {
		BitSet only = new BitSet();
		only.set(mod);
		ClientPlayConnectionEvents.Join listeners = Listeners.of(ClientPlayConnectionEvents.JOIN, only);
		joining = mod;
		try {
			listeners.onPlayReady(connection, sender, client);
		} catch (RuntimeException e) {
			LOG.info("{} hears again after the next tick that the player has joined: {}", Gates.nameOf(mod), e.toString());
			MissedStart.tryLater(() -> {
				if (client.getConnection() == connection && client.player != null) listeners.onPlayReady(connection, sender, client);
			});
		} finally {
			joining = -1;
		}
	}
}
