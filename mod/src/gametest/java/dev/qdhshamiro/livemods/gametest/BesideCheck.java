package dev.qdhshamiro.livemods.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;

//? if <26.3
import org.lwjgl.glfw.GLFW;

import dev.qdhshamiro.livemods.LiveMods;
import dev.qdhshamiro.livemods.engine.restart.SecondGame;
import dev.qdhshamiro.livemods.restart.GameRestart;
import dev.qdhshamiro.livemods.restart.HiddenWindow;

/**
 * With {@code -Dlivemods.test.beside=true} the player removes a mod and restarts out of a world. The next game
 * loads meanwhile, and writes down what it found when it had taken over.
 */
final class BesideCheck {
	private static final Path LEFT = AddingChecks.GAME.resolve("beside-check.txt");
	private static final String PROBE = "livemods-probe";

	/** @param seconds without a world */
	private record Report(boolean backInTheWorld, boolean modIsGone, boolean fileIsMoved, boolean windowIsThere, double seconds) {
	}

	private BesideCheck() {
	}

	static void run(ClientGameTestContext context, Path report) throws IOException {
		if (SecondGame.isSecond()) {
			second(context, report);
		} else if (Files.exists(LEFT)) {
			throw new AssertionError("The game restarted the other way");
		} else {
			first(context);
		}
	}

	private static void first(ClientGameTestContext context) throws IOException {
		context.worldBuilder().create();
		if (context.computeOnClient(client -> LiveMods.changes().remove(PROBE)).isEmpty()) throw new AssertionError("The mod cannot be removed");
		context.runOnClient(client -> GameRestart.now());
		AddingChecks.await(context, "the next game", () -> context.computeOnClient(client -> GameRestart.label().equals("Switch now")));
		if (!context.computeOnClient(client -> client.level != null)) throw new AssertionError("thrown out of the world");
		Files.writeString(LEFT, String.valueOf(System.currentTimeMillis()));
		context.runOnClient(client -> GameRestart.now());
		while (true) context.waitTick(); // until the game has ended
	}

	private static void second(ClientGameTestContext context, Path report) throws IOException {
		AddingChecks.await(context, "the world", () -> context.computeOnClient(client -> client.level != null && client.player != null && client.getOverlay() == null));
		double seconds = (System.currentTimeMillis() - Long.parseLong(Files.readString(LEFT))) / 1000.0;
		boolean moved;
		try (var files = Files.list(AddingChecks.MODS)) {
			moved = files.noneMatch(file -> file.getFileName().toString().contains("probe"));
		}
		Files.writeString(report, new Gson().toJson(new Report(true, !FabricLoader.getInstance().isModLoaded(PROBE), moved, context.computeOnClient(client -> isVisible(client.getWindow())), seconds)));
		Runtime.getRuntime().halt(0);
	}

	private static boolean isVisible(com.mojang.blaze3d.platform.Window window) {
		//? if <26.3 && >=1.21.9
		return !HiddenWindow.isHidden() && GLFW.glfwGetWindowAttrib(window.handle(), GLFW.GLFW_VISIBLE) == GLFW.GLFW_TRUE;
		//? else if <26.3
		//return !HiddenWindow.isHidden() && GLFW.glfwGetWindowAttrib(window.getWindow(), GLFW.GLFW_VISIBLE) == GLFW.GLFW_TRUE;
		//? else
		//return !HiddenWindow.isHidden();
	}
}
