package dev.qdhshamiro.livemods.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import com.google.gson.GsonBuilder;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import dev.qdhshamiro.livemods.engine.boost.Boost;
import dev.qdhshamiro.livemods.engine.boost.LateMods;
import dev.qdhshamiro.livemods.engine.boost.NotLiveException;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;
import dev.qdhshamiro.livemods.engine.load.Joined;
import dev.qdhshamiro.livemods.engine.load.LiveLoader;
import dev.qdhshamiro.livemods.engine.load.NewMods;
import dev.qdhshamiro.livemods.part.MissedCreation;

/**
 * With {@code -Dlivemods.join=<file>} the game loads all of its classes and then lets the mods in the folder {@code late}
 * join one after the other. That is the hardest case for Boost. There is no window, so what the mods do at their start
 * mostly fails and only counts as a note.
 */
public final class JoinCheck implements PreLaunchEntrypoint {
	/**
	 * @param problem why it needs a restart, null if it joined
	 * @param notes   what went wrong at its start
	 */
	/** @param waits hooks that only work from the next start on */
	private record Result(List<String> mods, String problem, double ms, int hooks, List<String> open, List<String> broken, List<String> waits, List<String> notes) {
		static Result restart(String problem) {
			return new Result(List.of(), problem, 0, 0, List.of(), List.of(), List.of(), List.of());
		}
	}

	@Override
	public void onPreLaunch() {
		String file = System.getProperty("livemods.join");
		if (file == null) return;
		int exit = 0;
		try {
			run(FabricLoader.getInstance().getGameDir(), Path.of(file));
		} catch (Throwable e) {
			e.printStackTrace();
			exit = 1;
		}
		System.out.flush();
		Runtime.getRuntime().halt(exit);
	}

	private static void run(Path game, Path report) throws IOException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		loadTheGame();
		MissedCreation.prepare();
		Boost.start(game.resolve("livemods"));
		LiveLoader loader = new LiveLoader(game);
		loader.clean();

		Map<String, Result> results = new LinkedHashMap<>();
		List<Path> waiting = new ArrayList<>();
		try (Stream<Path> jars = Files.list(game.resolve("late"))) {
			jars.sorted().forEach(waiting::add);
		}
		// a mod that needs another one gets its turn again once more of them are in
		for (int before = -1; before != waiting.size();) {
			before = waiting.size();
			for (Path jar : List.copyOf(waiting)) {
				Result result = join(loader, jar);
				results.put(jar.getFileName().toString(), result);
				// after each one, so that something is left if one of them never comes back
				Files.writeString(report, new GsonBuilder().setPrettyPrinting().serializeNulls().create().toJson(results));
				if (result.problem() == null) waiting.remove(jar);
			}
		}
	}

	private static void loadTheGame() throws IOException {
		long start = System.nanoTime();
		int count = 0;
		for (Path root : FabricLoader.getInstance().getModContainer("minecraft").orElseThrow().getRootPaths()) {
			List<String> names;
			try (Stream<Path> files = Files.walk(root)) {
				names = files.map(path -> root.relativize(path).toString().replace('\\', '/')).filter(name -> name.startsWith("net/minecraft/") && name.endsWith(".class"))
						.map(name -> name.substring(0, name.length() - ".class".length()).replace('/', '.')).toList();
			}
			for (String name : names) {
				try {
					Class.forName(name, false, JoinCheck.class.getClassLoader());
					count++;
				} catch (ClassNotFoundException | LinkageError e) {
					System.out.println("not loaded: " + name + ", " + e);
				}
			}
		}
		System.out.println("loaded " + count + " classes in " + (System.nanoTime() - start) / 1_000_000 + " ms");
	}

	private static Result join(LiveLoader loader, Path jar) {
		try {
			NewMods found = loader.look(List.of(jar));
			Joined joined = loader.join(found);
			List<String> mods = List.copyOf(found.ids());
			List<String> broken = mods.stream().flatMap(mod -> HookRegistry.of(mod).stream()).map(hook -> hook.target()).distinct().map(Audit::verify).filter(Objects::nonNull).toList();
			return new Result(mods, null, joined.nanos() / 1e6, mods.stream().mapToInt(mod -> HookRegistry.of(mod).size()).sum(),
					mods.stream().flatMap(mod -> HookRegistry.open(mod).stream()).map(Object::toString).toList(), broken,
					mods.stream().flatMap(mod -> LateMods.skipped(mod).stream()).toList(), joined.problems());
		} catch (NotLiveException e) {
			System.out.println("restart: " + jar.getFileName() + ": " + e.getMessage());
			if (e.getCause() != null) e.getCause().printStackTrace(System.out);
			return Result.restart(e.getMessage());
		} catch (RuntimeException | LinkageError e) {
			e.printStackTrace(System.out);
			return Result.restart("BUG " + e);
		}
	}
}
