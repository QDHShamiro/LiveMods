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
import dev.qdhshamiro.livemods.engine.boost.NotLiveException;
import dev.qdhshamiro.livemods.engine.change.Change.Kind;
import dev.qdhshamiro.livemods.engine.load.Joined;
import dev.qdhshamiro.livemods.engine.load.LiveLoader;
import dev.qdhshamiro.livemods.engine.load.NewMods;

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
	private final LiveLoader loader;

	/** @param game folder of the game */
	public Changes(Path game) {
		this.game = game.toAbsolutePath().normalize();
		journal = new Journal(this.game);
		loader = new LiveLoader(this.game);
	}

	/** A mod that was going to be removed stays if it goes on again. Empty if there is nothing to change. */
	public Optional<Outcome> turn(String mod, boolean on) {
		SwitchResult result = SwitchBoard.set(mod, on);
		if (result.moved().isEmpty()) return Optional.empty();
		List<String> moved = List.copyOf(result.moved());
		return Optional.of(keep(new Change(on ? Kind.ON : Kind.OFF, mod, on ? moved : List.of(), on ? List.of() : moved, on ? staying(moved) : List.of()), result));
	}

	private List<Move> staying(List<String> mods) {
		Map<Path, Path> leaving = journal.pending();
		return mods.stream().map(this::jarOf).flatMap(Optional::stream).filter(leaving::containsKey).map(jar -> new Move(name(leaving.get(jar)), name(jar))).toList();
	}

	/**
	 * Finds out whether new mods can join the running game. Changes nothing and can run on any thread.
	 *
	 * @param jars in the folder for mods, the one the player wants first
	 * @throws NotLiveException if they need a restart or do not fit. They run after the next start if their jars stay
	 */
	public NewMods look(List<Path> jars) throws NotLiveException {
		if (!jars.stream().allMatch(this::isInFolder)) throw new IllegalArgumentException(jars + " are not in the folder for mods");
		return loader.look(jars);
	}

	/**
	 * Lets new mods join.
	 *
	 * @return with the mods that failed at their start as missing
	 */
	public Outcome add(NewMods found) throws NotLiveException {
		Joined joined = loader.join(found);
		List<String> on = new ArrayList<>(joined.on());
		on.addAll(joined.woken());
		List<Move> moves = found.jars().stream().map(jar -> new Move(freeName(jar), name(jar))).toList();
		List<String> problems = new ArrayList<>(joined.problems());
		Change change = new Change(Kind.ADD, found.first(), on, List.of(), moves);
		save(change, problems);
		return new Outcome(change, joined.nanos(), List.copyOf(joined.broken()), problems);
	}

	/** Turns the mod off. Its jar goes into a folder of LiveMods when the game ends, so nothing is lost. */
	public Optional<Outcome> remove(String mod) {
		return jarOf(mod).flatMap(jar -> remove(mod, jar));
	}

	Optional<Outcome> remove(String mod, Path jar) {
		if (journal.pending().containsKey(jar)) return Optional.empty();
		SwitchResult result = SwitchBoard.set(mod, false);
		return Optional.of(keep(new Change(Kind.REMOVE, mod, List.of(), List.copyOf(result.moved()), List.of(new Move(name(jar), freeName(jar)))), result));
	}

	/** The jar of a mod in the folder for mods. Empty for the game, for mods inside other jars and for everything elsewhere. */
	public Optional<Path> jarOf(String mod) {
		Optional<ModOrigin> origin = FabricLoader.getInstance().getModContainer(mod).map(ModContainer::getOrigin)
				.filter(found -> found.getKind() == ModOrigin.Kind.PATH && found.getPaths().size() == 1);
		return origin.map(found -> found.getPaths().get(0).toAbsolutePath().normalize())
				.filter(jar -> isInFolder(jar) && Files.isRegularFile(jar));
	}

	private boolean isInFolder(Path jar) {
		return jar.toAbsolutePath().normalize().startsWith(game.resolve("mods"));
	}

	private String name(Path file) {
		return game.relativize(file.toAbsolutePath().normalize()).toString().replace('\\', '/');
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
		loader.clean();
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
		save(change, problems);
		return new Outcome(change, result.nanos(), missing(change.on()), problems);
	}

	private void save(Change change, List<String> problems) {
		try {
			journal.add(change);
		} catch (IOException e) {
			problems.add("not saved: " + e);
		}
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
