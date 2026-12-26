package dev.qdhshamiro.livemods.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

import com.google.gson.Gson;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;

import dev.qdhshamiro.livemods.LiveMods;
import dev.qdhshamiro.livemods.engine.restart.Rescue;

/**
 * With {@code -Dlivemods.test.break=throw|halt|hang} the late mod joins a world and then breaks the game. The game that
 * the rescue has started writes down what it found.
 */
final class RescueCheck {
	private static final Path LEFT = AddingChecks.GAME.resolve("rescue-check.txt");
	private static final String LATE = "livemods-late";
	private static final Path JAR = AddingChecks.MODS.resolve(LATE + ".jar");
	private static final Path PUT_AWAY = AddingChecks.MODS.resolve(LATE + ".jar.disabled");

	/** @param seconds from the join until the player is back */
	private record Report(boolean sameWorld, boolean modIsGone, boolean fileIsPutAway, boolean modIsRemembered, double seconds) {
	}

	private RescueCheck() {
	}

	static boolean isAsked() {
		return System.getProperty("livemods.test.break") != null;
	}

	static void run(ClientGameTestContext context, Path report) throws IOException {
		if (Files.exists(LEFT)) {
			second(context, report);
		} else {
			first(context);
		}
	}

	private static void first(ClientGameTestContext context) throws IOException {
		context.worldBuilder().create();
		if (!LiveMods.settings().boost()) AddingChecks.command(context, "livemods boost on");
		Files.copy(AddingChecks.GAME.resolve("late").resolve(LATE + ".jar"), JAR, StandardCopyOption.REPLACE_EXISTING);
		String world = context.computeOnClient(RescueCheck::world);
		Files.write(LEFT, List.of(String.valueOf(System.currentTimeMillis()), world));
		var added = AddingChecks.join(context, JAR);
		if (added.later() != null) throw new AssertionError(added);
		// the game ends or stands still meanwhile, the helper takes it from here
		AddingChecks.await(context, "the mod to break the game", () -> false);
	}

	private static void second(ClientGameTestContext context, Path report) throws IOException {
		AddingChecks.await(context, "the world", () -> context.computeOnClient(client -> client.getSingleplayerServer() != null
				&& client.player != null && client.getOverlay() == null));
		List<String> left = Files.readAllLines(LEFT);
		double seconds = (System.currentTimeMillis() - Long.parseLong(left.get(0))) / 1000.0;
		boolean isPutAway = Files.notExists(JAR) && Files.exists(PUT_AWAY);
		Path crashed = AddingChecks.GAME.resolve("livemods/crashed.json");
		boolean isRemembered = isPutAway && Files.exists(crashed) && Files.readString(crashed).contains(Rescue.hash(PUT_AWAY));
		Report found = new Report(context.computeOnClient(RescueCheck::world).equals(left.get(1)),
				!FabricLoader.getInstance().isModLoaded(LATE), isPutAway, isRemembered, seconds);
		Files.writeString(report, new Gson().toJson(found));
		Runtime.getRuntime().halt(0);
	}

	private static String world(Minecraft client) {
		return client.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();
	}
}
