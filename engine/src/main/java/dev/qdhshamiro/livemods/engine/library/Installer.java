package dev.qdhshamiro.livemods.engine.library;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

import dev.qdhshamiro.livemods.engine.boost.Boost;
import dev.qdhshamiro.livemods.engine.boost.NotLiveException;
import dev.qdhshamiro.livemods.engine.change.Changes;
import dev.qdhshamiro.livemods.engine.change.Changes.Outcome;
import dev.qdhshamiro.livemods.engine.change.Move;
import dev.qdhshamiro.livemods.engine.load.NewMods;
import dev.qdhshamiro.livemods.engine.restart.Rescue;
import dev.qdhshamiro.livemods.engine.source.Basket;
import dev.qdhshamiro.livemods.engine.source.Modrinth;
import dev.qdhshamiro.livemods.engine.source.Release;
import dev.qdhshamiro.livemods.engine.source.Source;

/**
 * Brings mods into the running game, one after the other, because the next one may need this one. Files and the internet
 * wait in the background, the mods join on the main thread of the game. Every result comes on the main thread.
 */
public final class Installer {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");

	/**
	 * @param mod   its name
	 * @param later why it only runs after a restart, null if it runs now
	 * @param retry the jar to give to {@link #tryLive}, null unless it was only kept out because it has crashed the game
	 */
	public record Report(String mod, Outcome outcome, String later, Path retry) {
		Report(String mod, Outcome outcome, String later) {
			this(mod, outcome, later, null);
		}
	}

	/** Gets a file from the internet, see {@code Downloads}. */
	public interface Fetch {
		Path get(Release release, Path folder) throws IOException;
	}

	private interface Work<T> {
		T run() throws IOException, NotLiveException;
	}

	/** Files on their way into the game. */
	private static final class Cargo {
		private final JarInfo mod;
		/** All in the folder for mods, the one the player wants first. */
		private final List<Path> jars = new ArrayList<>();
		/** What goes back to its place if this is taken back. */
		private final List<Move> moved = new ArrayList<>();
		/** Came from a download or as a copy, so nobody misses them. */
		private final List<Path> ours = new ArrayList<>();
		/** Joins even if it has crashed the game before. */
		private boolean isDared;

		private Cargo(JarInfo mod) {
			this.mod = mod;
		}
	}

	private final Path game;
	private final Path folder;
	private final String version;
	private final Library library;
	private final Changes changes;
	private final Fetch fetch;
	private final Executor background;
	private final Executor main;
	private final BooleanSupplier boost;
	private CompletableFuture<?> last = CompletableFuture.completedFuture(null);
	private volatile String step = "";
	private Rescue rescue;
	private final CrashList crashes;

	/**
	 * @param version of Minecraft
	 * @param boost   whether the player allows changes to parts of the game that are already in use
	 */
	public Installer(Path game, String version, Library library, Changes changes, Fetch fetch, Executor background, Executor main, BooleanSupplier boost) {
		this.game = game.toAbsolutePath().normalize();
		folder = this.game.resolve("livemods/downloads");
		this.version = version;
		this.library = library;
		this.changes = changes;
		this.fetch = fetch;
		this.background = background;
		this.main = main;
		this.boost = boost;
		crashes = new CrashList(this.game);
	}

	/** From now on a mod that crashes the game while it joins is taken back by a restart. */
	public void rescueWith(Rescue rescue) {
		this.rescue = rescue;
	}

	/**
	 * For the start of the game.
	 *
	 * @return what the player should read if a rescue has brought the game back
	 */
	public Optional<String> afterRescue() {
		try {
			Optional<Rescue.Note> note = Rescue.take(game);
			note.ifPresent(found -> crashes.add(found.mods()));
			return note.map(Rescue.Note::message);
		} catch (IOException e) {
			LOG.warn("The rescue did not say what happened", e);
			return Optional.empty();
		}
	}

	/** What it does right now, empty if it has nothing to do. */
	public String step() {
		return step;
	}

	/** Deletes what is left of earlier downloads. For the start of the game. */
	public void clean() {
		if (!Files.isDirectory(folder)) return;
		Set<Path> needed = changes.movesAtExit().keySet();
		try (Stream<Path> files = Files.list(folder)) {
			for (Path file : files.filter(file -> !needed.contains(file)).toList()) Files.delete(file);
		} catch (IOException e) {
			LOG.warn("Old downloads stay in {}: {}", folder, e.toString());
		}
	}

	/** Downloads a mod with everything it needs. If an older version runs, the new one takes its place after a restart. */
	public CompletableFuture<Report> install(Source source, Release wanted) {
		return start(() -> {
			step = "Looking for what " + wanted.file() + " needs";
			Basket basket = Basket.fill(source, wanted, source instanceof Modrinth modrinth ? library.projects(modrinth) : Set.of(), version);
			List<Path> files = new ArrayList<>();
			for (Release release : basket.releases()) {
				step = "Downloading " + release.file() + (basket.releases().size() == 1 ? "" : " (" + (files.size() + 1) + " of " + basket.releases().size() + ")");
				files.add(fetch.get(release, folder));
			}
			addUnlisted(source, files);
			return arrange(files);
		});
	}

	/** Some mods need more than their authors have told the source. Their files say so. */
	private void addUnlisted(Source source, List<Path> files) throws IOException {
		Set<String> there = new HashSet<>(library.stored().keySet());
		for (Path file : files) there.addAll(JarInfo.names(file));
		for (int i = 0; i < files.size(); i++) {
			for (String need : JarInfo.read(files.get(i)).needs()) {
				if (there.contains(need) || FabricLoader.getInstance().isModLoaded(need)) continue;
				Optional<Release> found = source.named(need, version);
				if (found.isEmpty()) continue;
				step = "Downloading " + found.get().file();
				Path file = fetch.get(found.get(), folder);
				Set<String> names = JarInfo.names(file);
				// a project with the name of a mod may hold something else
				if (names.contains(need)) {
					files.add(file);
					there.addAll(names);
				} else {
					Files.delete(file);
				}
			}
		}
	}

	/** Takes a copy of a jar from anywhere, for example one that was dropped onto the window. */
	public CompletableFuture<Report> copy(Path file) {
		return start(() -> {
			Files.createDirectories(folder);
			Path copy = folder.resolve(file.getFileName());
			Files.deleteIfExists(copy);
			return arrange(List.of(Files.copy(file, copy)));
		});
	}

	/** A jar that is in the folder for mods already, but does not run. */
	public CompletableFuture<Report> join(Path jar) {
		return join(jar, false);
	}

	/** Like {@link #join}, also for a mod that has crashed the game before. */
	public CompletableFuture<Report> tryLive(Path jar) {
		return join(jar, true);
	}

	private CompletableFuture<Report> join(Path jar, boolean isDared) {
		return start(() -> {
			Cargo cargo = new Cargo(JarInfo.read(jar));
			cargo.isDared = isDared;
			cargo.jars.add(jar);
			if (runs(cargo.mod) && !isRunning(cargo.mod, jar)) return replace(cargo);
			return check(cargo, List.of(cargo.mod));
		});
	}

	/** A running mod starts over, so that it reads its settings again. */
	public CompletableFuture<Report> reload(String modId) {
		return start(() -> {
			Path jar = changes.jarOf(modId).orElseThrow(() -> new IOException(modId + " has no file of its own"));
			String name = JarInfo.read(jar).name();
			step = "Checking " + name;
			startBoost();
			NewMods found = changes.lookAgain(List.of(jar));
			return () -> report(name, changes.reload(found));
		});
	}

	/** The jar of another version is in the folder for mods beside the running one. */
	private Work<Report> replace(Cargo cargo) throws IOException, NotLiveException {
		step = "Checking " + cargo.mod.name();
		startBoost();
		NewMods found = changes.lookAgain(cargo.jars);
		return () -> report(cargo.mod.name(), changes.replace(found, List.of()));
	}

	private void startBoost() throws IOException {
		if (boost.getAsBoolean()) Boost.start(game.resolve("livemods"));
	}

	private static Report report(String mod, Outcome outcome) {
		return new Report(mod, outcome, outcome.missing().isEmpty() ? null : failed(outcome.problems()));
	}

	/** A jar the loader ignores gets its real name back and joins. */
	public CompletableFuture<Report> wake(Path stored) {
		return start(() -> {
			JarInfo about = JarInfo.read(stored);
			if (runs(about)) throw new IOException("Another version of " + about.name() + " is running");
			Cargo cargo = new Cargo(about);
			wake(cargo, stored);
			return check(cargo, List.of(about));
		});
	}

	private void wake(Cargo cargo, Path stored) throws IOException {
		Move move = changes.bring(stored);
		cargo.moved.add(move);
		cargo.jars.add(changes.fileOf(move));
	}

	/** @param files outside of the folder for mods, the one the player wants first */
	private Work<Report> arrange(List<Path> files) throws IOException {
		JarInfo first = JarInfo.read(files.get(0));
		Map<Path, JarInfo> fresh = new LinkedHashMap<>(Map.of(files.get(0), first));
		for (Path file : files.subList(1, files.size())) {
			JarInfo about = JarInfo.read(file);
			// the source did not know that it is there. A newer one still comes, the new mod may need it
			if (runs(about) && !isNewer(about)) Files.delete(file);
			else fresh.put(file, about);
		}
		if (runs(first)) return update(first, List.copyOf(fresh.keySet()));

		Cargo cargo = new Cargo(first);
		Map<String, Path> stored = library.stored();
		for (Map.Entry<Path, JarInfo> file : fresh.entrySet()) {
			Path twin = stored.get(file.getValue().id());
			if (twin != null) cargo.moved.add(changes.putAway(twin));
			Path jar = changes.fileOf(changes.bring(file.getKey()));
			cargo.jars.add(jar);
			cargo.ours.add(jar);
		}
		return check(cargo, fresh.values());
	}

	private static boolean isNewer(JarInfo mod) {
		try {
			return Version.parse(mod.version()).compareTo(FabricLoader.getInstance().getModContainer(mod.id()).orElseThrow().getMetadata().getVersion()) > 0;
		} catch (VersionParsingException e) {
			return false;
		}
	}

	private static boolean runs(JarInfo mod) {
		return FabricLoader.getInstance().isModLoaded(mod.id());
	}

	/** Whether exactly this file runs, or the version in it and no file says whether it is the same. */
	private boolean isRunning(JarInfo mod, Path jar) throws IOException {
		Path running = changes.jarOf(mod.id()).orElse(null);
		if (running != null) return Files.mismatch(running, jar) == -1;
		return version(mod.id()).equals(mod.version());
	}

	private static String version(String mod) {
		return FabricLoader.getInstance().getModContainer(mod).orElseThrow().getMetadata().getVersion().getFriendlyString();
	}

	/** Another version of a running mod takes its place at once, and with the next start if that cannot be. */
	private Work<Report> update(JarInfo mod, List<Path> fresh) throws IOException {
		String running = version(mod.id());
		if (isRunning(mod, fresh.get(0))) throw new IOException(mod.name() + " " + running + " is running already");
		if (changes.jarOf(mod.id()).filter(jar -> !changes.movesAtExit().containsKey(jar)).isEmpty()) {
			throw new IOException(mod.name() + " cannot be replaced, its file is somewhere else or changes already");
		}
		step = "Checking " + mod.name();
		Cargo cargo = new Cargo(mod);
		List<Move> brought = new ArrayList<>();
		boolean isFine = false;
		try {
			for (Path file : fresh) {
				brought.add(changes.bring(file));
				cargo.jars.add(changes.fileOf(brought.get(brought.size() - 1)));
			}
			List<JarInfo> about = new ArrayList<>();
			for (Path jar : cargo.jars) about.add(JarInfo.read(jar));
			wakeNeeds(cargo, about);
			startBoost();
			NewMods found = changes.lookAgain(cargo.jars);
			isFine = true;
			return () -> swap(cargo, found, brought, fresh, running);
		} catch (NotLiveException e) {
			isFine = true;
			takeBack(cargo, brought);
			return () -> updateLater(mod, fresh, running);
		} finally {
			if (!isFine) takeBack(cargo, brought);
		}
	}

	private Report swap(Cargo cargo, NewMods found, List<Move> brought, List<Path> fresh, String running) throws IOException {
		try {
			return report(cargo.mod.name(), changes.replace(found, cargo.moved));
		} catch (NotLiveException e) {
			takeBack(cargo, brought);
			return updateLater(cargo.mod, fresh, running);
		}
	}

	private Report updateLater(JarInfo mod, List<Path> fresh, String running) throws IOException {
		Outcome outcome = changes.update(mod.id(), fresh)
				.orElseThrow(() -> new IOException(mod.name() + " cannot be replaced, its file is somewhere else or changes already"));
		return new Report(mod.name(), outcome, "Version " + mod.version() + " takes the place of " + running);
	}

	private void takeBack(Cargo cargo, List<Move> brought) throws IOException {
		for (Move move : brought) changes.takeBack(move);
		goBack(cargo);
	}

	private Work<Report> check(Cargo cargo, Collection<JarInfo> mods) throws IOException {
		step = "Checking " + cargo.mod.name();
		boolean isFine = false;
		try {
			wakeNeeds(cargo, mods);
			Optional<String> crashed = cargo.isDared ? Optional.empty() : crashes.why(cargo.jars);
			if (crashed.isPresent()) {
				isFine = true;
				return () -> new Report(cargo.mod.name(), changes.addLater(cargo.mod.id(), cargo.jars, cargo.moved), crashed.get(), cargo.jars.get(0));
			}
			// starts beside this check, so nobody waits for it
			if (rescue != null) rescue.prepare(cargo.jars);
			if (boost.getAsBoolean()) Boost.start(game.resolve("livemods"));
			NewMods found = changes.look(cargo.jars);
			isFine = true;
			return () -> add(cargo, found);
		} catch (NotLiveException e) {
			isFine = true;
			return () -> later(cargo, e);
		} finally {
			if (!isFine) goBack(cargo);
		}
	}

	/** The player may have what these mods need, just not in use. */
	private void wakeNeeds(Cargo cargo, Collection<JarInfo> mods) throws IOException {
		Map<String, Path> stored = library.stored();
		Set<Path> woken = new LinkedHashSet<>();
		Deque<JarInfo> open = new ArrayDeque<>(mods);
		while (!open.isEmpty()) {
			for (String need : open.poll().needs()) {
				Path jar = stored.get(need);
				if (jar != null && !FabricLoader.getInstance().isModLoaded(need) && woken.add(jar)) open.add(JarInfo.read(jar));
			}
		}
		for (Path jar : woken) wake(cargo, jar);
	}

	private static String failed(List<String> problems) {
		return "It failed at its start" + (problems.isEmpty() ? "" : ". " + problems.get(0));
	}

	private Report add(Cargo cargo, NewMods found) throws NotLiveException {
		if (rescue != null) rescue.watch();
		try {
			Outcome outcome = changes.add(found, cargo.moved);
			return new Report(cargo.mod.name(), outcome, outcome.missing().isEmpty() ? null : failed(outcome.problems()));
		} catch (NotLiveException e) {
			if (rescue != null) rescue.release();
			return later(cargo, e);
		}
	}

	private Report later(Cargo cargo, NotLiveException reason) throws NotLiveException {
		if (reason.fits()) return new Report(cargo.mod.name(), changes.addLater(cargo.mod.id(), cargo.jars, cargo.moved), reason.getMessage());
		goBack(cargo);
		throw reason;
	}

	/** The next start could fail with these files. Those the player has put there stay. */
	private void goBack(Cargo cargo) {
		try {
			for (Path jar : cargo.ours) Files.deleteIfExists(jar);
			for (Move move : cargo.moved) changes.takeBack(move);
		} catch (IOException e) {
			LOG.warn("Not everything went back", e);
		}
	}

	private CompletableFuture<Report> start(Work<Work<Report>> work) {
		CompletableFuture<Report> done = last.handle((before, problem) -> null).thenApplyAsync(none -> attempt(work), background)
				.thenApplyAsync(Installer::attempt, main).whenComplete((report, problem) -> step = "");
		last = done;
		return done;
	}

	private static <T> T attempt(Work<T> work) {
		try {
			return work.run();
		} catch (IOException | NotLiveException e) {
			throw new CompletionException(e);
		}
	}

	/** @return what the player should read when something went wrong */
	public static String reason(Throwable problem) {
		Throwable cause = problem instanceof CompletionException && problem.getCause() != null ? problem.getCause() : problem;
		boolean isForPlayers = cause instanceof NotLiveException || cause.getClass() == IOException.class;
		if (!isForPlayers) LOG.error("LiveMods has a problem", cause);
		return isForPlayers && cause.getMessage() != null ? cause.getMessage() : cause.toString();
	}
}
