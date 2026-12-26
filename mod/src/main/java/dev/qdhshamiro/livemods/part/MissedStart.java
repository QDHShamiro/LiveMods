package dev.qdhshamiro.livemods.part;

import java.util.BitSet;
import java.util.concurrent.Phaser;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
//? if >=1.21
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
//? if >=1.21.4 <1.21.6 {
/*import net.fabricmc.fabric.api.client.rendering.v1.HudLayerRegistrationCallback;
import net.fabricmc.fabric.impl.client.rendering.LayeredDrawerWrapperImpl;
*///?}

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

//? if >=1.21.4 <1.21.6
//import dev.qdhshamiro.livemods.mixin.HudAccess;

/** The game and the world have started without the new mods. {@link SessionPart} goes on from here. */
public final class MissedStart extends LatePart {
	private static final int LONGEST_WAIT_SECONDS = 5;
	/** Goes on whenever a tick begins. */
	private final Phaser ticks = new Phaser(1);

	public MissedStart() {
		ClientTickEvents.START_CLIENT_TICK.register(client -> ticks.arrive());
	}

	@Override
	public String name() {
		return "start";
	}

	@Override
	void tell(Minecraft client, BitSet mods) {
		//? if >=1.21.4 <1.21.6
		//Listeners.of(HudLayerRegistrationCallback.EVENT, mods).register(new LayeredDrawerWrapperImpl(((HudAccess) client.gui).livemods$layers()));
		clientStarted(client, mods);
		MinecraftServer server = client.getSingleplayerServer();
		int now = ticks.getPhase();
		if (server != null) server.execute(() -> {
			awaitTick(now);
			tell(server, mods);
		});
		if (client.level == null) return;
		Listeners.of(CommonLifecycleEvents.TAGS_LOADED, mods).onTagsLoaded(client.level.registryAccess(), true);
		//? if >=1.21
		worldChanged(client, mods);
	}

	/** There is no world yet when the game starts. Some mods only prepare what they have for one, others trip over it. */
	private static void clientStarted(Minecraft client, BitSet mods) {
		ClientLevel level = client.level;
		LocalPlayer player = client.player;
		client.level = null;
		client.player = null;
		try {
			Listeners.of(ClientLifecycleEvents.CLIENT_STARTED, mods).onClientStarted(client);
		} finally {
			client.level = level;
			client.player = player;
		}
	}

	/** Mods finish their own start in the first tick of the game, and no world opens before that. The world has to wait, else it would tick without them. */
	private void awaitTick(int now) {
		try {
			for (int tick = now; tick < now + 2; tick++) ticks.awaitAdvanceInterruptibly(tick, LONGEST_WAIT_SECONDS, TimeUnit.SECONDS);
		} catch (TimeoutException e) {
			// the game waits for the world itself
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	//? if >=1.21 {
	/** Fabric API for 1.21 and 1.21.2 lacks this event, and those versions share a jar with the next one. */
	private static void worldChanged(Minecraft client, BitSet mods) {
		try {
			Listeners.of(ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE, mods).afterWorldChange(client, client.level);
		} catch (NoClassDefFoundError missing) {
			// no mod can have asked for an event that is not there
		}
	}
	//?}

	private static void tell(MinecraftServer server, BitSet mods) {
		Listeners.of(ServerLifecycleEvents.SERVER_STARTING, mods).onServerStarting(server);
		for (ServerLevel level : server.getAllLevels()) Listeners.of(ServerWorldEvents.LOAD, mods).onWorldLoad(server, level);
		Listeners.of(ServerLifecycleEvents.SERVER_STARTED, mods).onServerStarted(server);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Listeners.of(ServerPlayConnectionEvents.INIT, mods).onPlayInit(player.connection, server);
			Listeners.of(ServerPlayConnectionEvents.JOIN, mods).onPlayReady(player.connection, ServerPlayNetworking.getSender(player), server);
		}
	}
}
