package dev.qdhshamiro.livemods.menu;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;

import dev.qdhshamiro.livemods.LiveMods;

/** Tells the menu when the player joins a server and leaves it, so that profiles can come and go with it. */
public final class ServerWatch {
	private static boolean isThere;
	/** Another thread says so. */
	private static volatile boolean isOver;

	private ServerWatch() {
	}

	public static void register() {
		ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> isOver = false);
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> isOver = true);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (!isThere || !hasLeft(client)) return;
			isThere = false;
			LiveMods.desk().leaves();
		});
	}

	/** Before the first word to the server, because some servers ask for mods right away. */
	public static void joins(String address) {
		isOver = false;
		isThere = true;
		LiveMods.desk().joins(address);
	}

	/** A server can send the player on to the next one, that also looks like an end for a moment. */
	private static boolean hasLeft(Minecraft client) {
		Screen screen = client.screen;
		if (client.level != null || screen instanceof ConnectScreen) return false;
		return isOver || screen instanceof TitleScreen || screen instanceof JoinMultiplayerScreen || screen instanceof DisconnectedScreen;
	}
}
