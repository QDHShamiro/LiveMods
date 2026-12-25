package dev.qdhshamiro.livemods.smoketest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.function.BooleanSupplier;

import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
//? if >=1.19.3 {
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
//?} else {
/*import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.DataPackConfig;
*///?}
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.board.SwitchResult;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;
import dev.qdhshamiro.livemods.late.Late;
import dev.qdhshamiro.livemods.menu.Entrances;
import dev.qdhshamiro.livemods.menu.MenuScreen;
import dev.qdhshamiro.livemods.probe.Probe;

/** The game test for versions in which Fabric has none. It walks through the menu and a world and then ends the game. */
public final class SmokeTest implements ClientModInitializer {
	private static final Path GAME = FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
	private static final Path REPORT = Path.of(System.getProperty("livemods.test.report", "livemods-report.json"));
	private static final int TIMES = Integer.getInteger("livemods.test.times", 20);
	private static final int MOST_TICKS = 20 * 120;
	private static final String JAR = "livemods-late.jar";

	/** @param ticks how long to wait once it is ready */
	private record Step(String name, BooleanSupplier ready, int ticks, Runnable check) {
	}

	private final Minecraft client = Minecraft.getInstance();
	private final Queue<Step> steps = new ArrayDeque<>();
	private int waited;
	private int readyFor;
	private int seenTicks;
	private int seenFrames;
	private double maxMs;

	@Override
	public void onInitializeClient() {
		if (Boolean.getBoolean("fabric.client.gametest")) ClientTickEvents.END_CLIENT_TICK.register(any -> next());
		steps.add(new Step("title", () -> client.getOverlay() == null && client.screen instanceof TitleScreen, 40, () -> {
			picture("title");
			Entrances.open();
		}));
		steps.add(new Step("menu", () -> client.screen instanceof MenuScreen, 40, () -> {
			picture("menu");
			client.screen.keyPressed(InputConstants.KEY_F12, 0, 0);
		}));
		steps.add(new Step("title again", () -> client.screen instanceof TitleScreen, 5, () -> client.schedule(this::createWorld)));
		steps.add(new Step("world", this::isPlaying, 60, () -> {
			equal("joins", 1, Probe.joins);
			expect("the command", hasCommand(Probe.COMMAND));
			expect("the key", press(Probe.KEY, InputConstants.KEY_F9));
			expect("the HUD and ticks", Probe.frames > 0 && Probe.ticks > 0);
			command("livemods off " + Probe.ID);
		}));
		steps.add(new Step("off", this::isPlaying, 5, () -> {
			equal("leaves", 1, Probe.leaves);
			seenTicks = Probe.ticks;
			seenFrames = Probe.frames;
		}));
		steps.add(new Step("still off", this::isPlaying, 10, () -> {
			equal("ticks while off", seenTicks, Probe.ticks);
			equal("frames while off", seenFrames, Probe.frames);
			expect("no command", !hasCommand(Probe.COMMAND));
			expect("no key", !press(Probe.KEY, InputConstants.KEY_F9));
			command("livemods on " + Probe.ID);
		}));
		steps.add(new Step("on", this::isPlaying, 10, () -> {
			equal("joins again", 2, Probe.joins);
			expect("the command again", hasCommand(Probe.COMMAND));
			expect("the key again", press(Probe.KEY, InputConstants.KEY_F9));
			expect("the HUD and ticks again", Probe.frames > seenFrames && Probe.ticks > seenTicks);
			for (int i = 0; i < TIMES * 2; i++) {
				SwitchResult result = SwitchBoard.set(Probe.ID, i % 2 == 1);
				equal("problems", List.of(), result.problems());
				maxMs = Math.max(maxMs, result.nanos() / 1e6);
			}
			copyLate();
			command("livemods boost on");
		}));
		steps.add(new Step("boost", this::isPlaying, 40, () -> command("livemods add " + JAR)));
		steps.add(new Step("a new mod", () -> isPlaying() && FabricLoader.getInstance().isModLoaded(Late.ID), 40, () -> {
			equal("what it missed", List.of(1, 1, 1, 1), List.of(Late.clientStarts, Late.serverStarts, Late.joins, Late.reads));
			expect("chunks, entities, ticks, frames and its mixin",
					Late.chunks > 0 && Late.entities > 0 && Late.ticks > 0 && Late.frames > 0 && Late.mixinTicks > 0);
			expect("its command", hasCommand(Late.COMMAND));
			Entrances.open();
		}));
		steps.add(new Step("menu in the world", () -> client.screen instanceof MenuScreen, 40, () -> {
			picture("world");
			report(List.of());
			client.stop();
		}));
	}

	private void next() {
		Step step = steps.peek();
		if (step == null) return;
		if (++waited > MOST_TICKS) {
			fail(step, "never came, there is " + client.screen + " with " + client.getOverlay());
			return;
		}
		if (!step.ready().getAsBoolean()) {
			readyFor = 0;
			return;
		}
		if (readyFor++ < step.ticks()) return;
		steps.remove();
		waited = 0;
		readyFor = 0;
		System.out.println("smoke test: " + step.name());
		try {
			step.check().run();
		} catch (Throwable e) {
			e.printStackTrace();
			fail(step, e.toString());
		}
	}

	private void fail(Step step, String problem) {
		report(List.of(step.name() + ": " + problem));
		System.out.flush();
		Runtime.getRuntime().halt(1);
	}

	private boolean isPlaying() {
		return client.level != null && client.player != null && client.screen == null && client.getOverlay() == null;
	}

	private void createWorld() {
		//? if <1.19.3 {
		/*RegistryAccess registries = RegistryAccess.builtinCopy().freeze();
		LevelSettings settings = new LevelSettings("smoke", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), DataPackConfig.DEFAULT);
		client.createWorldOpenFlows().createFreshLevel("smoke-" + System.currentTimeMillis(), settings, registries, WorldPresets.createNormalWorldFromPreset(registries));
		*///?} else {
		//? if >=1.21.2 {
		GameRules rules = new GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures());
		WorldOptions options = WorldOptions.testWorldWithRandomSeed();
		//?} else {
		/*GameRules rules = new GameRules();
		WorldOptions options = WorldOptions.defaultWithRandomSeed();
		*///?}
		LevelSettings settings = new LevelSettings("smoke", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
		String folder = "smoke-" + System.currentTimeMillis();
		//? if >=1.20.3
		client.createWorldOpenFlows().createFreshLevel(folder, settings, options, WorldPresets::createNormalWorldDimensions, client.screen);
		//? else
		//client.createWorldOpenFlows().createFreshLevel(folder, settings, options, WorldPresets::createNormalWorldDimensions);
		//?}
	}

	private static void copyLate() {
		try {
			Files.copy(GAME.resolve("late").resolve(JAR), GAME.resolve("mods").resolve(JAR), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private void command(String command) {
		//? if >=1.19.3
		client.getConnection().sendCommand(command);
		//? else
		//client.player.commandUnsigned(command);
	}

	private static boolean hasCommand(String name) {
		return ClientCommandManager.getActiveDispatcher().getRoot().getChild(name) != null;
	}

	private static boolean press(KeyMapping mapping, int key) {
		KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(key));
		return mapping.consumeClick();
	}

	private void picture(String name) {
		Screenshot.grab(GAME.toFile(), "smoke-" + name + ".png", client.getMainRenderTarget(), any -> {
		});
	}

	private void report(List<String> problems) {
		Map<String, Object> result = Map.of("mod", Probe.ID, "hooks", HookRegistry.of(Probe.ID).size(), "open", HookRegistry.open(Probe.ID).stream().map(Object::toString).toList(),
				"runsOn", 0, "runsOff", 0, "firstMs", maxMs, "maxMs", maxMs, "problems", problems);
		try {
			Files.writeString(REPORT, new GsonBuilder().setPrettyPrinting().create().toJson(List.of(result)));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static void equal(String what, Object expected, Object actual) {
		if (!expected.equals(actual)) throw new AssertionError(what + ": expected " + expected + " but was " + actual);
	}

	private static void expect(String what, boolean isTrue) {
		if (!isTrue) throw new AssertionError("Not there: " + what);
	}
}
