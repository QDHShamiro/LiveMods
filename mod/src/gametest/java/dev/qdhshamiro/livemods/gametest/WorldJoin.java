package dev.qdhshamiro.livemods.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.stream.Stream;

import com.google.gson.GsonBuilder;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import dev.qdhshamiro.livemods.LiveMods;
import dev.qdhshamiro.livemods.engine.library.Installer;
import dev.qdhshamiro.livemods.engine.library.Installer.Report;

/**
 * Adds the mods in the folder {@code late} one after the other while a world is open, like a player. {@link JoinCheck} looks
 * whether a mod fits into the game, this one whether it also starts and the game goes on with it.
 */
final class WorldJoin {
	/**
	 * @param problem why it needs a restart, null if it joined
	 * @param crash   what ended the game, null if it goes on
	 * @param notes   errors since it joined
	 */
	private record Result(String problem, String crash, List<String> notes) {
	}

	private static final int TICKS = 20;
	/** Fabric's words for a mod that is not in the game. */
	private static final String MISSING = "which is missing";

	private final ClientGameTestContext context;
	private final LogWatch log;
	private final Path report;
	private final Map<String, Result> results = new LinkedHashMap<>();

	WorldJoin(ClientGameTestContext context, LogWatch log, Path report) {
		this.context = context;
		this.log = log;
		this.report = report;
	}

	void run() throws IOException {
		if (!LiveMods.settings().boost()) AddingChecks.command(context, "livemods boost on");
		List<Path> waiting = new ArrayList<>();
		try (Stream<Path> jars = Files.list(AddingChecks.GAME.resolve("late"))) {
			jars.sorted().forEach(waiting::add);
		}
		Map<String, Result> refused = new LinkedHashMap<>();
		// a mod that needs another one gets its turn again once more of them are in
		for (int before = -1; before != waiting.size();) {
			before = waiting.size();
			for (Path jar : List.copyOf(waiting)) {
				String name = jar.getFileName().toString();
				// stays like this if the game does not survive it
				write(name, new Result(null, "the game ended when it was added", List.of()));
				Result result = join(jar);
				results.remove(name);
				if (result.problem() == null) {
					waiting.remove(jar);
					refused.remove(name);
					write(name, result);
				} else {
					refused.put(name, result);
					if (!result.problem().contains(MISSING)) waiting.remove(jar);
				}
			}
		}
		results.putAll(refused);
		write();
	}

	private Result join(Path late) throws IOException {
		log.take();
		Path jar = AddingChecks.MODS.resolve(late.getFileName());
		Files.copy(late, jar, StandardCopyOption.REPLACE_EXISTING);
		String problem;
		List<String> notes = new ArrayList<>();
		try {
			Report added = AddingChecks.join(context, jar);
			problem = added.later();
			if (added.outcome() != null) notes.addAll(added.outcome().problems());
		} catch (CompletionException e) {
			problem = Installer.reason(e);
		}
		if (problem != null) {
			Files.deleteIfExists(jar);
			return new Result(problem, null, notes);
		}
		AddingChecks.await(context, "the loading screen", () -> context.computeOnClient(client -> client.getOverlay() == null));
		context.waitTicks(TICKS);
		if (!ToggleTest.isDrawn(context)) notes.add("nothing is drawn any more");
		notes.addAll(log.take());
		return new Result(null, null, notes.stream().distinct().toList());
	}

	private void write(String jar, Result result) throws IOException {
		results.put(jar, result);
		write();
	}

	/** After each one, so that something is left if one of them ends the game. */
	private void write() throws IOException {
		Files.writeString(report, new GsonBuilder().setPrettyPrinting().serializeNulls().create().toJson(results));
	}
}
