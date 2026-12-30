package dev.qdhshamiro.livemods.engine.change;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.board.SwitchResult;
import dev.qdhshamiro.livemods.engine.boost.NotLiveException;
import dev.qdhshamiro.livemods.engine.change.Change.Kind;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;
import dev.qdhshamiro.livemods.engine.load.Joined;
import dev.qdhshamiro.livemods.engine.load.LiveLoader;
import dev.qdhshamiro.livemods.engine.load.NewMods;

/** Everything a player can do with a mod. It works at once, is still there after the next start, and can be taken back. */
public final class Changes {
	/** The loader does not look at files with this ending, and the Modrinth App uses it for the same purpose. */
	public static final String STORED = ".disabled";
	private static final String REMOVED = "livemods/removed/";

	/**
	 * @param missing  mods of this change that only change with a restart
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

	/**
	 * What goes off because it needs this mod comes back with it. A mod that was going to be removed stays if it goes on
	 * again. Empty if there is nothing to change.
	 */
	public Optional<Outcome> turn(String mod, boolean on) {
		Set<String> stuck = stuckWith(mod, on);
		if (!stuck.isEmpty()) return later(mod, on, List.copyOf(stuck));
		SwitchResult result = on ? SwitchBoard.back(mod, journal.wentWith(mod)) : SwitchBoard.set(mod, false);
		if (result.moved().isEmpty()) return Optional.empty();
		List<String> moved = List.copyOf(result.moved());
		return Optional.of(keep(new Change(on ? Kind.ON : Kind.OFF, mod, on ? moved : List.of(), on ? List.of() : moved, on ? staying(moved) : leaving(moved)), result));
	}

	/** Everything that would change with this mod, but only with a restart. Empty if it can change right now. */
	private Set<String> stuckWith(String mod, boolean on) {
		Set<String> mods = new LinkedHashSet<>(SwitchBoard.preview(mod, on, this::isWanted));
		if (mods.isEmpty()) return Set.of();
		if (on) mods.addAll(journal.wentWith(mod));
		return hasStuck(mods) || hasStuck(SwitchBoard.preview(mod, on)) ? mods : Set.of();
	}

	private static boolean hasStuck(Set<String> mods) {
		return mods.stream().anyMatch(HookRegistry::isStuck);
	}

	/** Whether the next start turns this mod off or on, because it cannot happen now. */
	public boolean isWaiting(String mod) {
		boolean off = journal.off().contains(mod);
		return Gates.isOn(mod) ? off : !off && hasStuck(SwitchBoard.preview(mod, true));
	}

	/** Whether the mod is on, or will be with the next start if it is waiting for that. */
	public boolean isWanted(String mod) {
		return Gates.isOn(mod) != isWaiting(mod);
	}

	public boolean canTurn(String mod, boolean on) {
		return SwitchBoard.hasSwitch(mod) && isWanted(mod) != on && (on || !isFixed(mod));
	}

	/** Whether only a restart can turn this mod off or on. */
	public boolean isStuck(String mod) {
		return !stuckWith(mod, !isWanted(mod)).isEmpty();
	}

	/** Whether this mod cannot even go off with a restart, because no jar in the folder for mods brings it. */
	public boolean isFixed(String mod) {
		return isWanted(mod) && !canLeave(stuckWith(mod, false));
	}

	private boolean canLeave(Collection<String> mods) {
		return mods.stream().filter(mod -> HookRegistry.isStuck(mod) && Gates.isOn(mod)).allMatch(mod -> holder(mod).filter(mods::contains).isPresent());
	}

	/** The game would crash if one of these mods changed now. */
	private Optional<Outcome> later(String mod, boolean on, List<String> mods) {
		if (!on && !canLeave(mods)) return Optional.empty();
		List<Move> moves = on ? staying(mods) : leaving(mods);
		Change change = new Change(on ? Kind.ON : Kind.OFF, mod, on ? mods : List.of(), on ? List.of() : mods, moves);
		List<String> problems = new ArrayList<>();
		save(change, problems);
		return Optional.of(new Outcome(change, 0, missing(change), problems));
	}

	/**
	 * Turns many mods at once, as one step to take back. Mods in neither list stay as they are.
	 *
	 * @param on they win if one of them needs a mod that shall be off
	 */
	public Optional<Outcome> profile(String name, Collection<String> on, Collection<String> off) {
		Set<String> before = unwanted();
		Set<String> after = new LinkedHashSet<>(before);
		for (String mod : off) if (!isFixed(mod)) after.addAll(SwitchBoard.preview(mod, false, other -> !after.contains(other)));
		for (String mod : on) after.removeAll(SwitchBoard.preview(mod, true, other -> !after.contains(other)));
		List<String> problems = new ArrayList<>();
		long nanos = move(off, false, problems) + move(on, true, problems);
		try {
			journal.settle(off.stream().filter(after::contains).toList());
		} catch (IOException e) {
			problems.add("not saved: " + e);
		}
		List<String> came = before.stream().filter(mod -> !after.contains(mod)).toList();
		List<String> went = after.stream().filter(mod -> !before.contains(mod)).toList();
		if (came.isEmpty() && went.isEmpty()) return Optional.empty();
		List<Move> moves = new ArrayList<>(staying(came));
		moves.addAll(leaving(went));
		Change change = new Change(Kind.PROFILE, name, came, went, moves);
		save(change, problems);
		return Optional.of(new Outcome(change, nanos, missing(change), problems));
	}

	private Set<String> unwanted() {
		Set<String> mods = new LinkedHashSet<>(Gates.off());
		mods.addAll(journal.off());
		mods.removeIf(mod -> isWanted(mod) || !FabricLoader.getInstance().isModLoaded(mod));
		return mods;
	}

	/** Mods that go off together with this one, itself included. */
	public Set<String> offWith(String mod) {
		return SwitchBoard.preview(mod, false, this::isWanted);
	}

	/** Mods with code that no switch reaches are only completely off if the next start does not load them. */
	private List<Move> leaving(List<String> mods) {
		Set<String> gone = new LinkedHashSet<>();
		mods.stream().filter(mod -> !HookRegistry.open(mod).isEmpty() || HookRegistry.isStuck(mod) && Gates.isOn(mod)).map(this::holder).flatMap(Optional::stream)
				.filter(mods::contains).forEach(mod -> gone.addAll(SwitchBoard.goneWith(mod)));
		return storing(gone);
	}

	/** The mod with the jar this one is in, often itself. */
	private Optional<String> holder(String mod) {
		Optional<ModContainer> holder = FabricLoader.getInstance().getModContainer(mod);
		while (holder.isPresent() && jarOf(holder.get().getMetadata().getId()).isEmpty()) holder = holder.get().getContainingMod();
		return holder.map(found -> found.getMetadata().getId());
	}

	/** This mod is off, but it goes on in threads of its own. The next start does not load it, it would start them again. */
	public void keepOut(String mod) throws IOException {
		if (Gates.isOn(mod) || jarOf(mod).isEmpty()) return;
		List<Move> moves = storing(SwitchBoard.goneWith(mod));
		if (!moves.isEmpty()) journal.extend(mod, moves);
	}

	private List<Move> storing(Set<String> mods) {
		Map<Path, Path> leaving = journal.pending();
		return mods.stream().map(this::jarOf).flatMap(Optional::stream).filter(jar -> !leaving.containsKey(jar))
				.map(jar -> new Move(name(jar), freeName("mods/", jar.getFileName() + STORED))).toList();
	}

	/** The old jar of an update leaves in any case, or two versions of a mod would be there. */
	private List<Move> staying(List<String> mods) {
		Map<Path, Path> leaving = journal.pending();
		return mods.stream().filter(mod -> !journal.isUpdating(mod)).map(this::jarOf).flatMap(Optional::stream).filter(leaving::containsKey).map(jar -> new Move(name(leaving.get(jar)), name(jar))).toList();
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
	 * @param moved files that have moved for this and go back when it is taken back. Jars that are not among them get out of
	 *              the way then
	 * @return with the mods that failed at their start as missing
	 */
	public Outcome add(NewMods found, List<Move> moved) throws NotLiveException {
		Joined joined = loader.join(found);
		List<String> on = new ArrayList<>(joined.on());
		on.addAll(joined.woken());
		List<String> problems = new ArrayList<>(joined.problems());
		Change change = new Change(Kind.ADD, found.first(), on, List.of(), arrived(found.jars(), moved));
		save(change, problems);
		return new Outcome(change, joined.nanos(), List.copyOf(joined.broken()), problems);
	}

	/** Like {@link #look}, but running mods of the same id are replaced by the ones in the jars. */
	public NewMods lookAgain(List<Path> jars) throws NotLiveException {
		if (!jars.stream().allMatch(this::isInFolder)) throw new IllegalArgumentException(jars + " are not in the folder for mods");
		return loader.lookAgain(jars);
	}

	/**
	 * Another version takes the place of a running mod, at once. The jar of the old one leaves when the game ends.
	 *
	 * @param moved as for {@link #add}
	 * @return with the mods that failed at their start as missing
	 */
	public Outcome replace(NewMods found, List<Move> moved) throws NotLiveException {
		if (found.gone().isEmpty()) return add(found, moved); // it came beside the one that runs
		List<Move> leaving = found.gone().stream().map(mod -> jarOf(mod.getMetadata().getId())).flatMap(Optional::stream)
				.filter(jar -> !found.jars().contains(jar) && !journal.pending().containsKey(jar))
				.map(jar -> new Move(name(jar), freeName(REMOVED, jar.getFileName().toString()))).toList();
		Joined joined = loader.join(found);
		List<Move> moves = new ArrayList<>(leaving);
		moves.addAll(arrived(found.jars(), moved));
		List<String> problems = new ArrayList<>(joined.problems());
		Change change = new Change(Kind.UPDATE, found.first(), List.of(), List.of(), moves);
		try {
			journal.addReplaced(change, leaving);
		} catch (IOException e) {
			problems.add("not saved: " + e);
		}
		return new Outcome(change, joined.nanos(), List.copyOf(joined.broken()), problems);
	}

	/** A running mod starts over with the same jar, to read its settings again. There is nothing to take back. */
	public Outcome reload(NewMods found) throws NotLiveException {
		Joined joined = loader.join(found);
		Change change = new Change(Kind.UPDATE, found.first(), List.of(), List.of(), List.of());
		return new Outcome(change, joined.nanos(), List.copyOf(joined.broken()), joined.problems());
	}

	/** After the files of a replacement went back, the old version can run again. */
	private List<String> replaceBack(Change back, List<String> problems) {
		List<Path> old = back.moves().stream().filter(move -> move.to().startsWith("mods/")).map(move -> game.resolve(move.to())).filter(Files::isRegularFile).toList();
		if (old.isEmpty()) return List.of(back.mod());
		try {
			Joined joined = loader.join(loader.lookAgain(old));
			problems.addAll(joined.problems());
			return List.copyOf(joined.broken());
		} catch (NotLiveException e) {
			return List.of(back.mod());
		}
	}

	/** The jars are in the folder for mods and run after the next start. */
	public Outcome addLater(String mod, List<Path> jars, List<Move> moved) {
		List<String> problems = new ArrayList<>();
		Change change = new Change(Kind.ADD, mod, List.of(), List.of(), arrived(jars, moved));
		save(change, problems);
		return new Outcome(change, 0, List.of(mod), problems);
	}

	private List<Move> arrived(List<Path> jars, List<Move> moved) {
		List<Move> moves = new ArrayList<>(moved);
		Set<String> known = moved.stream().map(Move::to).collect(Collectors.toSet());
		jars.stream().filter(jar -> !known.contains(name(jar))).forEach(jar -> moves.add(new Move(freeName(REMOVED, jar.getFileName().toString()), name(jar))));
		return List.copyOf(moves);
	}

	/** Puts a file into the folder for mods, under another name if this one is taken. Any thread. */
	public Move bring(Path file) throws IOException {
		String name = file.getFileName().toString();
		return moveNow(file, freeName("mods/", name.endsWith(STORED) ? name.substring(0, name.length() - STORED.length()) : name));
	}

	/** Puts a file that the game does not use where removed mods go. Any thread. */
	public Move putAway(Path file) throws IOException {
		return moveNow(file, freeName(REMOVED, file.getFileName().toString()));
	}

	/** Takes back {@link #bring} and {@link #putAway}. */
	public void takeBack(Move move) throws IOException {
		Files.move(fileOf(move), game.resolve(move.from()));
	}

	/** Where the file is after the move. */
	public Path fileOf(Move move) {
		return game.resolve(move.to());
	}

	private Move moveNow(Path from, String to) throws IOException {
		Path target = game.resolve(to);
		Files.createDirectories(target.getParent());
		Files.move(from, target);
		return new Move(name(from), to);
	}

	/**
	 * Another version takes the place of a mod with the next start.
	 *
	 * @param fresh its new jar and those it needs, somewhere in the folder of the game, but not among the mods
	 * @return empty if the mod has no jar of its own or leaves already
	 */
	public Optional<Outcome> update(String mod, List<Path> fresh) {
		Path jar = jarOf(mod).filter(file -> !journal.pending().containsKey(file)).orElse(null);
		if (jar == null) return Optional.empty();
		List<Move> moves = new ArrayList<>(List.of(new Move(name(jar), freeName(REMOVED, jar.getFileName().toString()))));
		for (Path file : fresh) {
			String name = file.getFileName().toString();
			moves.add(new Move(name(file), name.equals(jar.getFileName().toString()) ? name(jar) : freeName("mods/", name)));
		}
		List<String> problems = new ArrayList<>();
		Change change = new Change(Kind.UPDATE, mod, List.of(), List.of(), moves);
		save(change, problems);
		return Optional.of(new Outcome(change, 0, List.of(mod), problems));
	}

	/**
	 * Turns the mod off. Its jar goes into a folder of LiveMods when the game ends, so nothing is lost. Mods that need it
	 * are stored, because the loader would not start with them.
	 */
	public Optional<Outcome> remove(String mod) {
		return jarOf(mod).flatMap(jar -> remove(mod, jar));
	}

	/** @param jar can also be one that does not run */
	public Optional<Outcome> remove(String mod, Path jar) {
		Path going = journal.pending().get(jar);
		if (going != null && isRemoved(going)) return Optional.empty();
		Set<String> gone = new LinkedHashSet<>(SwitchBoard.goneWith(mod));
		gone.remove(mod);
		SwitchResult result = SwitchBoard.set(mod, false);
		List<Move> moves = new ArrayList<>(storing(gone));
		moves.add(new Move(name(going == null ? jar : going), freeName(REMOVED, jar.getFileName().toString())));
		return Optional.of(keep(new Change(Kind.REMOVE, mod, List.of(), List.copyOf(result.moved()), moves), result));
	}

	private boolean isRemoved(Path file) {
		return file.startsWith(game.resolve(REMOVED));
	}

	/** Whether this file will be gone after the game has ended. */
	public boolean isLeaving(Path jar) {
		Path going = journal.pending().get(jar);
		return going != null && isRemoved(going);
	}

	/** Whether this jar came with LiveMods and waits for the next start, or is already there for a second game. */
	public boolean isExpected(Path jar) {
		return journal.brought(name(jar)) || journal.pending().containsValue(jar);
	}

	/** Whether another version takes the place of this mod with the next start. */
	public boolean isUpdating(String mod) {
		return journal.isUpdating(mod);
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
		boolean wasReplaced = back.kind() == Kind.UPDATE && !journal.isUpdating(back.mod());
		long nanos = move(back.on(), true, problems) + move(back.off(), false, problems);
		try {
			journal.undone();
		} catch (IOException e) {
			problems.add("not saved: " + e);
		}
		return Optional.of(new Outcome(back, nanos, wasReplaced ? replaceBack(back, problems) : missing(back), problems));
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
		return new Outcome(change, result.nanos(), missing(change), problems);
	}

	private void save(Change change, List<String> problems) {
		try {
			journal.add(change);
		} catch (IOException e) {
			problems.add("not saved: " + e);
		}
	}

	private static long move(Collection<String> mods, boolean on, List<String> problems) {
		long nanos = 0;
		for (String mod : mods) {
			SwitchResult result = SwitchBoard.set(mod, on);
			nanos += result.nanos();
			problems.addAll(result.problems());
		}
		return nanos;
	}

	private static List<String> missing(Change change) {
		return Stream.concat(change.on().stream().filter(mod -> !FabricLoader.getInstance().isModLoaded(mod) || !Gates.isOn(mod)),
				change.off().stream().filter(mod -> FabricLoader.getInstance().isModLoaded(mod) && Gates.isOn(mod))).toList();
	}

	/** @param folder inside the folder of the game, with a slash at the end */
	private String freeName(String folder, String file) {
		String name = folder + file;
		Set<Path> taken = Set.copyOf(journal.pending().values());
		for (int i = 2; Files.exists(game.resolve(name)) || taken.contains(game.resolve(name)); i++) name = folder + i + "-" + file;
		return name;
	}
}
