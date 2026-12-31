package dev.qdhshamiro.livemods.smoketest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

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
import dev.qdhshamiro.livemods.engine.gate.Gates;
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
	private final List<Map<String, Object>> results = new ArrayList<>();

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
			expect("the key", press(Probe.KEY, InputConstants.KEY_F10));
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
			expect("no key", !press(Probe.KEY, InputConstants.KEY_F10));
			command("livemods on " + Probe.ID);
		}));
		// a slow computer does ten ticks in one frame
		steps.add(new Step("on", () -> isPlaying() && Probe.frames > seenFrames && Probe.ticks > seenTicks, 10, () -> {
			equal("joins again", 2, Probe.joins);
			expect("the command again", hasCommand(Probe.COMMAND));
			expect("the key again", press(Probe.KEY, InputConstants.KEY_F10));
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
			results.add(result(Probe.ID, 0, 0, maxMs, maxMs, List.of()));
			write();
			client.setScreen(null);
		}));
		Stream.of(System.getProperty("livemods.test.mods", "").split(",")).map(String::strip).filter(mod -> !mod.isEmpty()).forEach(this::turn);
		steps.add(new Step("end", () -> true, 0, client::stop));
	}

	/** Turns the mod of somebody else off and on, and looks whether the game still draws the ground. */
	private void turn(String mod) {
		Turns turns = new Turns(mod);
		for (int i = 0; i < TIMES; i++) {
			steps.add(new Step(mod + " is on", () -> isDrawn(turns), 3, () -> turns.set(false)));
			steps.add(new Step(mod + " goes", this::isPlaying, 0, turns::count)); // calls that were already on their way
			steps.add(new Step(mod + " is off", () -> isDrawn(turns), 3, () -> turns.set(true)));
		}
		steps.add(new Step(mod + " is back", () -> isDrawn(turns), 3, () -> {
			results.add(result(mod, turns.runsOn, turns.runsOff, turns.firstMs, turns.maxMs, turns.problems.stream().distinct().toList()));
			write();
		}));
	}

	private boolean isDrawn(Turns turns) {
		if (!isPlaying()) return false;
		//? if >=1.20.2 {
		if (client.levelRenderer.countRenderedSections() > 0) return true;
		//?} else {
		/*if (client.levelRenderer.countRenderedChunks() > 0) return true;
		*///?}
		if (waited < MOST_TICKS / 4) return false;
		turns.problems.add("nothing is drawn while it is " + (Gates.isOn(turns.mod) ? "on" : "off"));
		return true;
	}

	private static final class Turns {
		private final String mod;
		private final List<String> problems = new ArrayList<>();
		private long runs;
		private long runsOn;
		private long runsOff;
		private double firstMs;
		private double maxMs;

		Turns(String mod) {
			this.mod = mod;
		}

		void set(boolean on) {
			long since = HookRegistry.runs(mod) - runs;
			if (on) runsOff += since;
			else runsOn += since;
			SwitchResult result = SwitchBoard.set(mod, on);
			problems.addAll(result.problems());
			if (result.moved().isEmpty()) problems.add("no switch");
			if (firstMs == 0) firstMs = result.nanos() / 1e6;
			maxMs = Math.max(maxMs, result.nanos() / 1e6);
			if (on && runsOff > 0) problems.add("calls while off");
			count();
		}

		void count() {
			runs = HookRegistry.runs(mod);
		}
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
		results.add(result(Probe.ID, 0, 0, maxMs, maxMs, List.of(step.name() + ": " + problem)));
		write();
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

	private static Map<String, Object> result(String mod, long runsOn, long runsOff, double firstMs, double maxMs, List<String> problems) {
		return Map.of("mod", mod, "hooks", HookRegistry.of(mod).size(), "open", HookRegistry.open(mod).stream().map(Object::toString).toList(),
				"runsOn", runsOn, "runsOff", runsOff, "callbacks", 0, "firstMs", firstMs, "maxMs", maxMs, "problems", problems);
	}

	private void write() {
		try {
			Files.writeString(REPORT, new GsonBuilder().setPrettyPrinting().create().toJson(results));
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
