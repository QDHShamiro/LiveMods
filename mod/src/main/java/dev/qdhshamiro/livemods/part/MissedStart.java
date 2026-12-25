package dev.qdhshamiro.livemods.part;

import java.util.BitSet;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

//? if >=1.21.4 <1.21.6
//import dev.qdhshamiro.livemods.mixin.HudAccess;

/** The game and the world have started without the new mods. {@link SessionPart} goes on from here. */
public final class MissedStart extends LatePart {
	@Override
	public String name() {
		return "start";
	}

	@Override
	void tell(Minecraft client, BitSet mods) {
		//? if >=1.21.4 <1.21.6
		//Listeners.of(HudLayerRegistrationCallback.EVENT, mods).register(new LayeredDrawerWrapperImpl(((HudAccess) client.gui).livemods$layers()));
		Listeners.of(ClientLifecycleEvents.CLIENT_STARTED, mods).onClientStarted(client);
		MinecraftServer server = client.getSingleplayerServer();
		if (server != null) server.execute(() -> tell(server, mods));
		if (client.level == null) return;
		Listeners.of(CommonLifecycleEvents.TAGS_LOADED, mods).onTagsLoaded(client.level.registryAccess(), true);
		//? if >=1.21
		worldChanged(client, mods);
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
