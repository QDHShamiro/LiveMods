package dev.qdhshamiro.livemods.part;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkTracker;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.storage.LevelResource;

import dev.qdhshamiro.livemods.LiveMods;
import dev.qdhshamiro.livemods.engine.gate.OpenWorld;
//? if >=1.20
import dev.qdhshamiro.livemods.mixin.QuickPlayAccess;

/** Leaves the world of the player and brings them back, for the few mods that cannot change in an open one. */
public final class WorldDoor implements OpenWorld.Door {
	/** So many ticks nothing may load any more, new mods often bring resources. */
	private static final int CALM = 5;
	private static Set<String> heart;
	/** The folder of the world that opens again, or null. */
	private static String next;
	private static int calm;

	@Override
	public boolean isOpen() {
		Minecraft client = Minecraft.getInstance();
		return client != null && client.getSingleplayerServer() != null;
	}

	@Override
	public Set<String> heart() {
		if (heart == null) {
			Set<String> names = new HashSet<>(Set.of(DistanceManager.class.getName(), ChunkHolder.class.getName(), LevelLightEngine.class.getName()));
			for (Field field : DistanceManager.class.getDeclaredFields()) {
				if (ChunkTracker.class.isAssignableFrom(field.getType())) names.add(field.getType().getName());
			}
			heart = names;
		}
		return heart;
	}

	@Override
	public boolean close() {
		//? if >=1.20 {
		Minecraft client = Minecraft.getInstance();
		IntegratedServer world = client.getSingleplayerServer();
		if (world == null) return true;
		if (world.isPublished()) {
			LiveMods.desk().tell("This changes how worlds are loaded. Leave yours first, others can play in it.");
			return false;
		}
		String folder = world.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();
		LiveMods.desk().tell("This changes how worlds are loaded. Yours is saved and opens again.");
		leave(client);
		calm = 0;
		next = folder;
		return true;
		//?} else {
		/*LiveMods.desk().tell("This changes how worlds are loaded. Leave yours first.");
		return false;
		*///?}
	}

	/** The same as the button in the menu. */
	private static void leave(Minecraft client) {
		//? if >=1.21.9 {
		client.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
		//?} else if >=1.21.6 {
		/*client.level.disconnect(ClientLevel.DEFAULT_QUIT_MESSAGE);
		client.disconnectWithSavingScreen();
		client.setScreen(new TitleScreen());
		*///?} else if >=1.20.2 {
		/*client.level.disconnect();
		client.disconnect();
		client.setScreen(new TitleScreen());
		*///?} else {
		/*client.level.disconnect();
		client.clearLevel();
		client.setScreen(new TitleScreen());
		*///?}
	}

	/** Whether the player is on the way back into the world. */
	public static boolean isOpening() {
		return next != null;
	}

	/** The mods are in place by now. Somebody who goes somewhere else meanwhile is not brought back. */
	public static void tick(Minecraft client) {
		if (next == null) return;
		if (client.level != null || !(client.screen instanceof TitleScreen)) next = null;
		else if (client.getOverlay() != null) calm = 0;
		else if (++calm > CALM) open(client);
	}

	private static void open(Minecraft client) {
		String folder = next;
		next = null;
		//? if >=1.20
		QuickPlayAccess.livemods$joinWorld(client, folder);
	}
}
