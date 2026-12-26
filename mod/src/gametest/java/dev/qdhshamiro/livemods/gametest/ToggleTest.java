package dev.qdhshamiro.livemods.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import com.google.gson.GsonBuilder;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.qdhshamiro.livemods.LiveMods;
import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.change.Changes.Outcome;
import dev.qdhshamiro.livemods.engine.compat.Libraries;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;
import dev.qdhshamiro.livemods.part.HeldWorld;
import dev.qdhshamiro.livemods.probe.Probe;

/** Turns real mods off and on in a real world, again and again. Which ones is said by {@code -Dlivemods.test.mods=a,b}. */
public final class ToggleTest implements FabricClientGameTest {
	private static final int TIMES = Integer.getInteger("livemods.test.times", 20);
	/** Many mods are tried one after the other, LiveMods itself has been tested before. */
	private static final boolean ONLY_TOGGLE = Boolean.getBoolean("livemods.test.only");
	/** No mod is turned off, those in the folder {@code late} are added instead. */
	private static final boolean ONLY_JOIN = Boolean.getBoolean("livemods.test.join");
	private static final double LIMIT_MS = 100;
	private static final int MOST_TICKS = 400;
	private static final Path REPORT = Path.of(System.getProperty("livemods.test.report", "livemods-report.json"));

	/**
	 * @param runsOn  calls into the mod while it was on, 0 means the test saw nothing of it
	 * @param runsOff calls into the mod while it was off, has to be 0
	 * @param open    hooks without a switch
	 * @param stuck   whether only a restart can turn it off, because the game would crash
	 * @param callbacks how many of its callbacks libraries like MaLiLib had while it was on
	 */
	private record Result(String mod, Set<String> moved, int hooks, List<String> open, boolean stuck, long runsOn, long runsOff, int callbacks,
			double firstMs, double maxMs, List<String> problems) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		List<Result> results = new ArrayList<>();
		HeldWorld.takeTurns();
		try {
			if (Boolean.getBoolean("livemods.test.beside")) {
				BesideCheck.run(context, REPORT);
				return;
			}
			if (RescueCheck.isAsked()) {
				RescueCheck.run(context, REPORT);
				return;
			}
			if (!ONLY_TOGGLE) MenuChecks.onTitle(context);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		try (LogWatch log = new LogWatch(); TestSingleplayerContext world = context.worldBuilder().create()) {
			//? if <26.1 {
			world.getClientWorld().waitForChunksRender();
			//?} else if <26.2 {
			/*world.getClientLevel().waitForChunksRender();
			*///?} else {
			/*world.getConnection().waitForChunksRender();
			*///?}
			if (!ONLY_TOGGLE) {
				ProbeChecks.run(context, world);
				MenuChecks.inWorld(context);
				AddingChecks.run(context);
				ShaderChecks.run(context, world);
			}
			if (ONLY_JOIN) {
				new WorldJoin(context, log, REPORT).run();
				return;
			}
			log.take();
			System.out.println("LiveMods test: from here on mods go off and on"); // compat.py looks for it
			mods().forEach(mod -> {
				results.add(toggle(context, log, mod));
				write(results);
			});
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		List<String> failed = results.stream().filter(result -> !result.problems().isEmpty()).map(Result::mod).toList();
		if (!failed.isEmpty()) throw new AssertionError("Failed: " + failed + ", see " + REPORT.toAbsolutePath());
	}

	private static Stream<String> mods() {
		return Stream.concat(ONLY_TOGGLE ? Stream.empty() : Stream.of(Probe.ID), Stream.of(System.getProperty("livemods.test.mods", "").split(","))
				.map(String::strip).filter(mod -> !mod.isEmpty()));
	}

	private static Result toggle(ClientGameTestContext context, LogWatch log, String mod) {
		Set<String> moved = context.computeOnClient(client -> SwitchBoard.preview(mod, false));
		List<String> problems = new ArrayList<>();
		if (moved.isEmpty()) problems.add("no switch");
		boolean stuck = context.computeOnClient(client -> LiveMods.changes().isStuck(mod));
		long runsOn = 0;
		long runsOff = 0;
		int callbacks = callbacks(context, mod);
		double first = 0;
		double max = 0;
		for (int i = 0; i < TIMES && !moved.isEmpty() && !stuck; i++) {
			long before = HookRegistry.runs(mod);
			context.waitTicks(2);
			runsOn += HookRegistry.runs(mod) - before;

			double off = change(context, mod, false, problems);
			context.waitTick(); // calls that were already on their way
			before = HookRegistry.runs(mod);
			context.waitTicks(3);
			runsOff += HookRegistry.runs(mod) - before;
			if (callbacks(context, mod) > 0) problems.add("a library still calls it");
			if (!isDrawn(context)) problems.add("nothing is drawn while it is off");

			double on = change(context, mod, true, problems);
			if (i == 0) first = Math.max(off, on);
			max = Math.max(max, Math.max(off, on));
			if (!isDrawn(context)) problems.add("nothing is drawn after it came back");
			for (String other : moved) if (!Gates.isOn(other)) problems.add(other + " did not come back");
		}
		context.waitTicks(5);
		problems.addAll(log.take());
		if (callbacks(context, mod) != callbacks) problems.add("not all callbacks came back");
		if (runsOff > 0) problems.add(runsOff + " calls while off");
		// how long a shader loads is up to Iris
		if (max >= LIMIT_MS && !moved.contains("iris")) problems.add("slower than " + LIMIT_MS + " ms");
		return new Result(mod, moved, HookRegistry.of(mod).size(), HookRegistry.open(mod).stream().map(Object::toString).toList(),
				stuck, runsOn, runsOff, callbacks, first, max, problems.stream().distinct().toList());
	}

	/** The ground can take a moment. */
	static boolean isDrawn(ClientGameTestContext context) {
		for (int i = 0; i < MOST_TICKS; i++) {
			if (context.computeOnClient(client -> client.levelRenderer.countRenderedSections()) > 0) return true;
			context.waitTick();
		}
		return false;
	}

	private static int callbacks(ClientGameTestContext context, String mod) {
		try {
			return context.computeOnClient(client -> new Libraries(() -> client).callbacks(Gates.gateOf(mod)));
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static double change(ClientGameTestContext context, String mod, boolean on, List<String> problems) {
		Outcome result = context.computeOnClient(client -> LiveMods.changes().turn(mod, on).orElseThrow());
		problems.addAll(result.problems());
		if (!result.missing().isEmpty()) problems.add("needs a restart: " + result.missing());
		return result.nanos() / 1e6;
	}

	private static void write(List<Result> results) {
		try {
			Files.writeString(REPORT, new GsonBuilder().setPrettyPrinting().create().toJson(results));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
