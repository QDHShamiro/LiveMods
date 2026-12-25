package dev.qdhshamiro.livemods.restart;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.mojang.logging.LogUtils;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;

import org.slf4j.Logger;

import dev.qdhshamiro.livemods.LiveMods;
import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.restart.GameCommand;
import dev.qdhshamiro.livemods.engine.restart.GameCommand.Place;
import dev.qdhshamiro.livemods.engine.restart.QuickRestart;

/** Ends the game and brings the player back to the same server or world. */
public final class GameRestart {
	private static final Logger LOG = LogUtils.getLogger();
	private static final QuickRestart HELPER = new QuickRestart(FabricLoader.getInstance().getGameDir());
	private static Place place;

	private GameRestart() {
	}

	/** Saves and closes everything the way the button in the menu does. */
	public static void now() {
		Minecraft client = Minecraft.getInstance();
		place = placeOf(client);
		client.stop();
	}

	private static Place placeOf(Minecraft client) {
		IntegratedServer world = client.getSingleplayerServer();
		if (world != null) return Place.world(world.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString());
		ServerData server = client.getCurrentServer();
		//? if >=1.20.2
		boolean isRealm = server != null && server.isRealm();
		//? else
		//boolean isRealm = client.isConnectedToRealms();
		return server == null || isRealm || client.level == null ? Place.MENU : Place.server(server.ip);
	}

	/** Called when the game has decided to end, before anything is closed. */
	public static void onStop() {
		SwitchBoard.openAll();
		Map<Path, Path> moves = LiveMods.changes().movesAtExit();
		if (place == null && moves.isEmpty()) return;
		List<String> command = place == null ? List.of()
				: GameCommand.ofThisGame(FabricLoader.getInstance().getLaunchArguments(false), place);
		try {
			HELPER.prepare(moves, command);
		} catch (IOException e) {
			LOG.error("The helper for the restart did not start", e);
		}
	}

	/** Called when the game has loaded. */
	static QuickRestart helper() {
		return HELPER;
	}
}
