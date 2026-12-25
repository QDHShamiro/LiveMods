package dev.qdhshamiro.livemods.engine.change;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.board.SwitchResult;
import dev.qdhshamiro.livemods.engine.change.Change.Kind;

/** Everything a player can do with a mod. It works at once, is still there after the next start, and can be taken back. */
public final class Changes {
	private static final String REMOVED = "livemods/removed/";

	/**
	 * @param missing  mods that belong to this change but are not loaded, only a restart brings them back
	 * @param problems empty if everything worked
	 */
	public record Outcome(Change change, long nanos, List<String> missing, List<String> problems) {
	}

	private final Path game;
	private final Journal journal;

	/** @param game folder of the game */
	public Changes(Path game) {
		this.game = game.toAbsolutePath().normalize();
		journal = new Journal(this.game);
	}

	/** @return empty if there is nothing to change */
	public Optional<Outcome> turn(String mod, boolean on) {
		SwitchResult result = SwitchBoard.set(mod, on);
		if (result.moved().isEmpty()) return Optional.empty();
		List<String> moved = List.copyOf(result.moved());
		return Optional.of(keep(new Change(on ? Kind.ON : Kind.OFF, mod, on ? moved : List.of(), on ? List.of() : moved, List.of()), result));
	}

	/** Turns the mod off. Its jar goes into a folder of LiveMods when the game ends, so nothing is lost. */
	public Optional<Outcome> remove(String mod) {
		return jarOf(mod).flatMap(jar -> remove(mod, jar));
	}

	Optional<Outcome> remove(String mod, Path jar) {
		String from = game.relativize(jar).toString().replace('\\', '/');
		if (journal.pending().containsKey(jar)) return Optional.empty();
		SwitchResult result = SwitchBoard.set(mod, false);
		return Optional.of(keep(new Change(Kind.REMOVE, mod, List.of(), List.copyOf(result.moved()), List.of(new Move(from, freeName(jar)))), result));
	}

	/** The jar of a mod in the folder for mods. Empty for the game, for mods inside other jars and for everything elsewhere. */
	public Optional<Path> jarOf(String mod) {
		Optional<ModOrigin> origin = FabricLoader.getInstance().getModContainer(mod).map(ModContainer::getOrigin)
				.filter(found -> found.getKind() == ModOrigin.Kind.PATH && found.getPaths().size() == 1);
		return origin.map(found -> found.getPaths().get(0).toAbsolutePath().normalize())
				.filter(jar -> jar.startsWith(game.resolve("mods")) && Files.isRegularFile(jar));
	}

	/** What {@link #undo()} would take back. */
	public Optional<Change> last() {
		return journal.last();
	}

	public Optional<Outcome> undo() {
		Optional<Change> last = journal.last();
		if (last.isEmpty()) return Optional.empty();
		Change back = last.get().back();
		List<String> problems = new ArrayList<>();
		long nanos = move(back.on(), true, problems) + move(back.off(), false, problems);
		try {
			journal.undone();
		} catch (IOException e) {
			problems.add("not saved: " + e);
		}
		return Optional.of(new Outcome(back, nanos, missing(back.on()), problems));
	}

	/**
	 * Call this once the game has started. Turns off what was off the last time.
	 *
	 * @param takenBack the last moves made the game crash
	 */
	public List<String> started(boolean takenBack) {
		List<String> problems = new ArrayList<>();
		Set<String> loaded = FabricLoader.getInstance().getAllMods().stream().map(mod -> mod.getMetadata().getId()).collect(Collectors.toSet());
		try {
			journal.started(loaded, takenBack);
		} catch (IOException e) {
			problems.add("not saved: " + e);
		}
		move(List.copyOf(journal.off()), false, problems);
		return problems;
	}

	/** What has to be renamed after the game has ended. */
	public Map<Path, Path> movesAtExit() {
		return journal.pending();
	}

	private Outcome keep(Change change, SwitchResult result) {
		List<String> problems = new ArrayList<>(result.problems());
		try {
			journal.add(change);
		} catch (IOException e) {
			problems.add("not saved: " + e);
		}
		return new Outcome(change, result.nanos(), missing(change.on()), problems);
	}

	private static long move(List<String> mods, boolean on, List<String> problems) {
		long nanos = 0;
		for (String mod : mods) {
			SwitchResult result = SwitchBoard.set(mod, on);
			nanos += result.nanos();
			problems.addAll(result.problems());
		}
		return nanos;
	}

	private static List<String> missing(List<String> mods) {
		return mods.stream().filter(mod -> !FabricLoader.getInstance().isModLoaded(mod)).toList();
	}

	private String freeName(Path jar) {
		String name = REMOVED + jar.getFileName();
		Set<Path> taken = Set.copyOf(journal.pending().values());
		for (int i = 2; Files.exists(game.resolve(name)) || taken.contains(game.resolve(name)); i++) {
			name = REMOVED + i + "-" + jar.getFileName();
		}
		return name;
	}
}
