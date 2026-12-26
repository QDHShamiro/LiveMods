package dev.qdhshamiro.livemods.restart;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.mojang.logging.LogUtils;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;

import org.slf4j.Logger;

import dev.qdhshamiro.livemods.LiveMods;
import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.restart.GameCommand;
import dev.qdhshamiro.livemods.engine.restart.GameCommand.Place;
import dev.qdhshamiro.livemods.engine.restart.QuickRestart;
import dev.qdhshamiro.livemods.engine.restart.Rescue;
import dev.qdhshamiro.livemods.engine.restart.SecondGame;
import dev.qdhshamiro.livemods.engine.restart.SwitchReminder;
import dev.qdhshamiro.livemods.menu.Entrances;
//? if >=1.20
import dev.qdhshamiro.livemods.mixin.QuickPlayAccess;

/** Ends the game and brings the player back to the same server or world. */
public final class GameRestart {
	private static final Logger LOG = LogUtils.getLogger();
	private static final QuickRestart HELPER = new QuickRestart(FabricLoader.getInstance().getGameDir());
	private static final Rescue RESCUE = new Rescue(FabricLoader.getInstance().getGameDir(),
			() -> GameCommand.ofThisGame(FabricLoader.getInstance().getLaunchArguments(false), Place.MENU), GameRestart::lastPlace, GameRestart::isLoading);
	private static Place place;
	private static SecondGame second;
	private static boolean isReady;
	private static boolean cannotLoadBeside;
	private static int ticks;
	private static final SwitchReminder REMINDER = new SwitchReminder();

	private GameRestart() {
	}

	/** The next game loads next to this one if it can. Otherwise this one ends first. */
	public static void now() {
		Minecraft client = Minecraft.getInstance();
		if (second != null && !isStillRight()) forget();
		if (second == null) {
			if (cannotLoadBeside || !loadBeside()) end(client);
		} else if (second.state() == SecondGame.State.READY) {
			end(client);
		} else {
			LiveMods.desk().tell("The new game is still loading. You can go on playing.");
		}
	}

	/** Whether a second game loads or waits. */
	public static boolean hasNext() {
		return second != null;
	}

	/** What the next click on the button does. */
	public static String label() {
		return second == null ? "Restart now" : isReady ? "Switch now" : "Loading...";
	}

	/** Saves and closes everything the way the button in the menu does. */
	private static void end(Minecraft client) {
		place = placeOf(client);
		client.stop();
	}

	private static boolean loadBeside() {
		//? if <1.20 || >=26.3 <26.4 {
		/*return false;
		*///?} else {
		try {
			second = SecondGame.start(FabricLoader.getInstance().getGameDir(), LiveMods.changes().movesAtExit(),
					GameCommand.ofThisGame(FabricLoader.getInstance().getLaunchArguments(false), Place.MENU));
		} catch (IOException e) {
			LOG.info("No second game next to this one: {}", e.toString());
			return false;
		}
		RESCUE.second(second.process());
		REMINDER.reset();
		isReady = false;
		LiveMods.desk().tell("The new game loads in the background. You can go on playing.");
		return true;
		//?}
	}

	private static boolean isStillRight() {
		return second.isStillRight(LiveMods.changes().movesAtExit());
	}

	private static void forget() {
		second.stop();
		second = null;
	}

	/** Looks after the next game. Nobody is thrown out of a world for it. */
	public static void tick(Minecraft client) {
		if (second == null || place != null || ++ticks % 10 != 0) return;
		SecondGame.State state = second.state();
		if (state == SecondGame.State.FAILED) {
			forget();
			cannotLoadBeside = true;
			LiveMods.desk().tell("The new game did not start, so this one goes on. Restart again to try it without this one.");
		} else if (state == SecondGame.State.READY && !isStillRight()) {
			// the player has changed something meanwhile
			forget();
			if (!loadBeside()) LiveMods.desk().tell("Restart once more for your last change.");
		} else if (state == SecondGame.State.READY && client.level == null && client.screen instanceof TitleScreen) {
			end(client);
		} else if (state == SecondGame.State.READY) {
			isReady = true;
			REMINDER.say(client.screen != null, Entrances.switchKey(), System.nanoTime()).ifPresent(LiveMods.desk()::tell);
		}
	}

	/** Only a second game waits here, until the first one has ended. */
	static Place waitForTurn(Minecraft client) throws IOException {
		if (!SecondGame.isSecond()) return Place.MENU;
		client.getSoundManager().stop();
		try {
			return SecondGame.waitForTurn(FabricLoader.getInstance().getGameDir());
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return Place.MENU;
		} finally {
			client.options.load(); // the player may have changed them in the first game
			HiddenWindow.show(client.getWindow());
		}
	}

	static void goTo(Minecraft client, Place place) {
		//? if >=1.20 {
		if (place.option() == null) return;
		if (place.equals(Place.world(place.value()))) QuickPlayAccess.livemods$joinWorld(client, place.value());
		else QuickPlayAccess.livemods$joinServer(client, place.value());
		//?}
	}

	/** Brings the game back if a mod that joins crashes or freezes it. */
	public static Rescue rescue() {
		return RESCUE;
	}

	private static boolean isLoading() {
		Minecraft client = Minecraft.getInstance();
		return client.getOverlay() != null;
	}

	/** @return null while a world opens or closes. Its screens are the ones that Escape does not close */
	private static Place lastPlace() {
		Minecraft client = Minecraft.getInstance();
		Screen screen = client.screen;
		Place now = placeOf(client);
		return now != Place.MENU || screen instanceof TitleScreen || screen != null && screen.shouldCloseOnEsc() ? now : null;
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
		if (second != null) {
			moves = leaveTo(second, moves);
			if (moves.isEmpty()) return;
		}
		if (place == null && moves.isEmpty()) return;
		List<String> command = place == null || second != null ? List.of()
				: GameCommand.ofThisGame(FabricLoader.getInstance().getLaunchArguments(false), place);
		try {
			HELPER.prepare(moves, command);
		} catch (IOException e) {
			LOG.error("The helper for the restart did not start", e);
		}
	}

	/** @return what is left to rename */
	private static Map<Path, Path> leaveTo(SecondGame next, Map<Path, Path> moves) {
		if (place != null) {
			try {
				return next.handOver(place);
			} catch (IOException e) {
				LOG.error("The next game does not know where to go", e);
			}
		}
		// the player only wanted to close the game
		next.stop();
		second = null; // the helper has to do it all
		return moves;
	}

	/** Called when the game has loaded. */
	static QuickRestart helper() {
		return HELPER;
	}
}
