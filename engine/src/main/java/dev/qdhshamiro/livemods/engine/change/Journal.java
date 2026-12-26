package dev.qdhshamiro.livemods.engine.change;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import dev.qdhshamiro.livemods.engine.change.Change.Kind;
import dev.qdhshamiro.livemods.engine.util.Json;

import com.google.gson.JsonParseException;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

/** Keeps in {@code livemods/state.json} which mods are off, which files still have to move, and how to take it all back. Any thread may ask. */
final class Journal {
	static final int STEPS = 50;
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");

	private static final class State {
		private final Set<String> off = new LinkedHashSet<>();
		/** Mods that a profile wants off, so none of them comes back with another one. */
		private Set<String> settled = new LinkedHashSet<>();
		private final List<Move> pending = new ArrayList<>();
		private final List<Change> history = new ArrayList<>();

		boolean isComplete() {
			if (settled == null) settled = new LinkedHashSet<>(); // written by an older LiveMods
			return off != null && pending != null && history != null && off.stream().allMatch(Objects::nonNull) && pending.stream().allMatch(Change::isComplete)
					&& history.stream().allMatch(change -> change != null && change.isComplete());
		}
	}

	private final Path game;
	private final Path file;
	private State state;

	Journal(Path game) {
		this.game = game;
		file = game.resolve("livemods/state.json");
		state = read();
	}

	private State read() {
		if (!Files.exists(file)) return new State();
		try {
			State read = Json.PRETTY.fromJson(Files.readString(file), State.class);
			if (read != null && read.isComplete()) return read;
			LOG.error("{} is not complete, starting with a new one", file);
		} catch (IOException | JsonParseException e) {
			LOG.error("{} is not readable, starting with a new one", file, e);
		}
		try {
			Files.move(file, file.resolveSibling("state.broken.json"), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			LOG.warn("Could not keep the broken file", e);
		}
		return new State();
	}

	synchronized Set<String> off() {
		return Set.copyOf(state.off);
	}

	synchronized Optional<Change> last() {
		return state.history.isEmpty() ? Optional.empty() : Optional.of(state.history.get(state.history.size() - 1));
	}

	/** Mods that only went off because they need this one, and that nobody has touched since. */
	synchronized Set<String> wentWith(String mod) {
		Set<String> touched = new HashSet<>();
		for (int i = state.history.size() - 1; i >= 0; i--) {
			Change change = state.history.get(i);
			if (change.off().contains(mod)) {
				if (change.kind() == Kind.PROFILE || !change.mod().equals(mod)) return Set.of();
				return change.off().stream().filter(other -> !other.equals(mod) && !touched.contains(other) && !state.settled.contains(other)).collect(Collectors.toCollection(LinkedHashSet::new));
			}
			touched.addAll(change.on());
			touched.addAll(change.off());
			// it may have been off already
			if (change.kind() == Kind.REMOVE) touched.add(change.mod());
		}
		return Set.of();
	}

	/** These are off because someone wants it, not because of another mod. */
	synchronized void settle(Collection<String> mods) throws IOException {
		if (state.settled.addAll(mods)) save();
	}

	synchronized boolean brought(String file) {
		return state.history.stream().anyMatch(change -> change.kind() == Kind.ADD && change.moves().stream().anyMatch(move -> move.to().equals(file)));
	}

	synchronized boolean isUpdating(String mod) {
		return state.history.stream().filter(change -> change.kind() == Kind.UPDATE && change.mod().equals(mod))
				.anyMatch(change -> change.moves().stream().allMatch(move -> isPending(move.to())));
	}

	/** What the files have to be called once the game has ended. */
	synchronized Map<Path, Path> pending() {
		Map<Path, Path> moves = new LinkedHashMap<>();
		for (Move move : state.pending) moves.put(game.resolve(move.from()), game.resolve(move.to()));
		return moves;
	}

	synchronized void add(Change change) throws IOException {
		apply(change);
		if (change.kind() != Kind.ADD) change.moves().forEach(this::queue);
		state.history.add(change);
		if (state.history.size() > STEPS) state.history.remove(0);
		save();
	}

	/** A change that has happened in the running game. Only the files that are in its way still have to move. */
	synchronized void addReplaced(Change change, List<Move> leaving) throws IOException {
		leaving.forEach(this::queue);
		state.history.add(change);
		if (state.history.size() > STEPS) state.history.remove(0);
		save();
	}

	/** More files that have to move because this mod is off. */
	synchronized void extend(String mod, List<Move> moves) throws IOException {
		for (int i = state.history.size() - 1; i >= 0; i--) {
			Change change = state.history.get(i);
			if (!change.off().contains(mod)) continue;
			List<Move> all = new ArrayList<>(change.moves());
			all.addAll(moves);
			state.history.set(i, new Change(change.kind(), change.mod(), change.on(), change.off(), all));
			break;
		}
		moves.forEach(this::queue);
		save();
	}

	/** Forgets the last change, after its mods are back where they were. */
	synchronized void undone() throws IOException {
		Change back = state.history.remove(state.history.size() - 1).back();
		apply(back);
		back.moves().forEach(this::queue);
		save();
	}

	private void apply(Change change) {
		state.off.addAll(change.off());
		change.on().forEach(state.off::remove);
		change.on().forEach(state.settled::remove);
	}

	/** A file that moves twice moves once, and one that would come back stays where it is. */
	private void queue(Move move) {
		for (Move earlier : state.pending) {
			if (!earlier.to().equals(move.from())) continue;
			state.pending.remove(earlier);
			if (!earlier.from().equals(move.to())) state.pending.add(new Move(earlier.from(), move.to()));
			return;
		}
		state.pending.add(move);
	}

	/**
	 * The game runs again. The files may have moved by now, and the player may have changed some by hand.
	 *
	 * @param takenBack the last moves made the game crash
	 */
	synchronized void started(Collection<String> loaded, boolean takenBack) throws IOException {
		if (takenBack) state.pending.clear();
		state.pending.removeIf(move -> !exists(move.from()));
		state.off.retainAll(loaded);
		state.settled.retainAll(state.off);
		state.history.removeIf(change -> !change.moves().stream().allMatch(move -> exists(move.to()) || isPending(move.to())));
		save();
	}

	private boolean isPending(String target) {
		return state.pending.stream().anyMatch(move -> move.to().equals(target));
	}

	private boolean exists(String path) {
		return Files.exists(game.resolve(path));
	}

	private void save() throws IOException {
		Files.createDirectories(file.getParent());
		Path fresh = file.resolveSibling("state.json.new");
		Files.writeString(fresh, Json.PRETTY.toJson(state));
		Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}
}
