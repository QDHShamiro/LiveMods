package dev.qdhshamiro.livemods.part;

import java.util.BitSet;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;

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
	private static final long LONGEST_WAIT = TimeUnit.SECONDS.toNanos(15);
	/** Mods join in the middle of a turn, and the rest of it does not know them yet. */
	private static final int WHOLE_TURN = 2;
	private static final Queue<News> NEWS = new ConcurrentLinkedQueue<>();
	/** How often the game has gone through a tick and has drawn after it. */
	private static volatile int turns;
	private static boolean hasTicked;

	/** What new mods still have to hear about a world, in its own thread. */
	private record News(MinecraftServer server, Runnable telling, int turn, long since) {
		/** Mods finish their own start in the first tick of the game or when it draws after it, and no world opens before that. */
		boolean isDue() {
			return turns - turn >= WHOLE_TURN || System.nanoTime() - since > LONGEST_WAIT;
		}
	}

	public MissedStart() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> hasTicked = true);
	}

	/** The game calls this whenever it has drawn. */
	public static void drawn() {
		if (hasTicked) turns = turns + 1; // only this thread writes
		hasTicked = false;
	}

	/** @param telling runs in the thread of the world, in the order of these calls */
	static void tellLater(MinecraftServer server, Runnable telling) {
		NEWS.removeIf(each -> each.server != server); // it has closed in the meantime
		NEWS.add(new News(server, telling, turns, System.nanoTime()));
	}

	/**
	 * A world asks this before it takes packets and before it moves on. A new mod has to know the world by then.
	 *
	 * @return false if it has to stand still, because a mod is not ready for it
	 */
	public static boolean tellNews() {
		for (News each : NEWS) {
			if (!each.server.isSameThread()) continue;
			if (!each.isDue()) return false;
			if (NEWS.remove(each)) each.telling.run();
		}
		return true;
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
		if (server != null) tellLater(server, () -> tell(server, mods));
		tellTags(client, mods);
		//? if >=1.21
		if (client.level != null) worldChanged(client, mods);
	}

	/** Mods look in their files for what belongs to a tag, so they hear this again when they have read those. */
	static void tellTags(Minecraft client, BitSet mods) {
		if (client.level != null) Listeners.of(CommonLifecycleEvents.TAGS_LOADED, mods).onTagsLoaded(client.level.registryAccess(), true);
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
