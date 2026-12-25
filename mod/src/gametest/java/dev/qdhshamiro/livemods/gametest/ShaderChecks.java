package dev.qdhshamiro.livemods.gametest;

import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;

/** A shader draws the whole world, so somebody should look at the pictures too. Runs with {@code gametest.py --shader}. */
final class ShaderChecks {
	private static final boolean WANTED = Boolean.getBoolean("livemods.test.shader");
	private static final int LOADS = 40;

	private ShaderChecks() {
	}

	static void run(ClientGameTestContext context, TestSingleplayerContext world) {
		if (!WANTED) return;
		if (!FabricLoader.getInstance().isModLoaded("iris")) throw new AssertionError("Iris is missing");
		look(context, "shader-1-on", true);
		set(context, "iris", false);
		look(context, "shader-2-off", false);
		set(context, "iris", true);
		look(context, "shader-3-on-again", true);
		// takes Iris with it, and the game has to draw the world on its own
		set(context, "sodium", false);
		look(context, "shader-4-without-sodium", false);
		// Sodium does not see these chunks arrive
		world.getServer().runCommand("tp @a 1000 ~ 1000");
		look(context, "shader-5-far-away", false);
		set(context, "iris", true);
		look(context, "shader-6-all-back", true);
	}

	private static void set(ClientGameTestContext context, String mod, boolean on) {
		List<String> problems = context.computeOnClient(client -> SwitchBoard.set(mod, on).problems());
		if (!problems.isEmpty()) throw new AssertionError(mod + ": " + problems);
	}

	private static void look(ClientGameTestContext context, String picture, boolean shader) {
		context.waitTicks(LOADS);
		AddingChecks.await(context, picture + ", nothing is drawn", () -> context.computeOnClient(client -> client.levelRenderer.countRenderedSections()) > 0);
		boolean found = context.computeOnClient(client -> isShaderOn());
		context.takeScreenshot(picture);
		if (found != shader) throw new AssertionError(picture + ": shader is " + (found ? "on" : "off"));
	}

	private static boolean isShaderOn() {
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			return (boolean) api.getMethod("isShaderPackInUse").invoke(api.getMethod("getInstance").invoke(null));
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}
}
