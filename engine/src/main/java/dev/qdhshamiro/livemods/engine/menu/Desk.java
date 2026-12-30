package dev.qdhshamiro.livemods.engine.menu;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.boost.LateMods;
import dev.qdhshamiro.livemods.engine.change.Change;
import dev.qdhshamiro.livemods.engine.change.Changes;
import dev.qdhshamiro.livemods.engine.change.Changes.Outcome;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;
import dev.qdhshamiro.livemods.engine.library.Installer;
import dev.qdhshamiro.livemods.engine.library.Installer.Arrival;
import dev.qdhshamiro.livemods.engine.library.Installer.Report;
import dev.qdhshamiro.livemods.engine.library.Installer.Wanted;
import dev.qdhshamiro.livemods.engine.library.Library;
import dev.qdhshamiro.livemods.engine.library.Library.Item;
import dev.qdhshamiro.livemods.engine.library.Library.Place;
import dev.qdhshamiro.livemods.engine.menu.Game.Pack;
import dev.qdhshamiro.livemods.engine.owner.OwnThreads;
import dev.qdhshamiro.livemods.engine.profile.Profiles;
import dev.qdhshamiro.livemods.engine.profile.Profiles.Origin;
import dev.qdhshamiro.livemods.engine.profile.Profiles.Profile;
import dev.qdhshamiro.livemods.engine.settings.Settings;
import dev.qdhshamiro.livemods.engine.source.CurseForge;
import dev.qdhshamiro.livemods.engine.source.Downloads;
import dev.qdhshamiro.livemods.engine.source.GitHub;
import dev.qdhshamiro.livemods.engine.source.Kind;
import dev.qdhshamiro.livemods.engine.source.Modrinth;
import dev.qdhshamiro.livemods.engine.source.ModrinthPack;
import dev.qdhshamiro.livemods.engine.source.Project;
import dev.qdhshamiro.livemods.engine.source.Release;
import dev.qdhshamiro.livemods.engine.source.Source;

/** Everything the menu can do, without how it looks. Also works while the menu is closed. Belongs to the main thread of the game. */
public final class Desk {
	private static final long SECOND = 1_000_000_000;
	private static final long UPDATES_LAST = 30 * 60 * SECOND;

	enum State {
		/** Everything it does can go on and off right now. */
		LIVE("Live"),
		/** Parts of it have no switch. */
		RESTART("Restart"),
		/** The game would crash if it changed now. */
		STUCK("Restart"),
		/** Changes with the next start. */
		GOING("Off after restart"), COMING("On after restart"), OFF("Off"), PARTLY("Partly off"), ALWAYS("Always on"), UPDATING("New version after restart"), REMOVED("Removed"),
		/** Its jar is there, but nobody has tried to let it join. */
		NEW("New"), LATER("After restart"), STORED("Not loaded"), BROKEN("Damaged");

		final String label;

		State(String label) {
			this.label = label;
		}
	}

	/**
	 * @param open    how many of its changes to the game have no switch
	 * @param threads that go on although it is off
	 */
	record Mod(Item item, State state, boolean on, int open, List<String> threads, Release update) {
		String name() {
			return item.about().name();
		}

		boolean hasSwitch() {
			return state != State.ALWAYS && state != State.REMOVED && state != State.BROKEN;
		}
	}

	enum Tone { GOOD, PLAIN, WARNING, BAD }

	/** @param action null if there is nothing to click */
	record Toast(String text, Tone tone, long until, String action, Runnable run) {
	}

	/** @param threads null if nobody looked */
	private record Scan(List<Item> items, Map<String, List<String>> threads) {
	}

	interface Work<T> {
		T run() throws IOException;
	}

	private final Game game;
	private final Settings settings;
	private final Library library;
	private final Changes changes;
	private final Installer installer;
	private final Profiles profiles;
	private final Downloads downloads = new Downloads();
	private final Modrinth modrinth = new Modrinth();
	private final Function<String, List<Source>> sources;
	private List<Item> items = List.of();
	private List<Mod> mods = List.of();
	/** Names of all mods with a jar here, running or not. */
	private Set<String> names = Set.of();
	private volatile String unpacking = "";
	private Map<String, Release> updates = Map.of();
	private Set<String> projects = Set.of();
	private final Set<String> installed = new HashSet<>();
	private final Set<String> busy = new HashSet<>();
	private final Set<Path> seen = new HashSet<>();
	private Map<String, List<String>> threads = Map.of();
	private Map<String, List<String>> before = Map.of();
	private int looks = 2;
	private final List<Toast> toasts = new ArrayList<>();
	private boolean open;
	private boolean started;
	private boolean scanned;
	private boolean scanning;
	private boolean checking;
	private long nextScan;
	private long nextCheck;
	private String joining;
	private final Map<Path, String> risky = new HashMap<>();

	public Desk(Game game, Settings settings, Library library, Changes changes, Installer installer, Profiles profiles) {
		this(game, settings, library, changes, installer, profiles, null);
	}

	/** @param sources gets the key for CurseForge, null for the usual ones */
	Desk(Game game, Settings settings, Library library, Changes changes, Installer installer, Profiles profiles, Function<String, List<Source>> sources) {
		this.game = game;
		this.settings = settings;
		this.library = library;
		this.changes = changes;
		this.installer = installer;
		this.profiles = profiles;
		GitHub github = new GitHub();
		this.sources = sources != null ? sources : key -> key.isEmpty() ? List.of(modrinth, github) : List.of(modrinth, new CurseForge(key), github);
	}

	Game game() {
		return game;
	}

	Settings settings() {
		return settings;
	}

	Downloads downloads() {
		return downloads;
	}

	Library library() {
		return library;
	}

	/** For the first moment in which all mods are ready. */
	public void started() {
		started = true;
		nextScan = System.nanoTime();
		if (joining == null) leaves();
		else joins(joining);
	}

	/** Call this again and again, also while the menu is closed. */
	public void tick() {
		long now = System.nanoTime();
		if (started && !scanning && now - nextScan >= 0 && (open || settings.watch() || !scanned)) scan();
		if (open && !checking && now - nextCheck >= 0) check();
		toasts.removeIf(toast -> now - toast.until() > 0);
	}

	void open(boolean open) {
		this.open = open;
		if (open) nextScan = System.nanoTime();
		refresh();
	}

	private void scan() {
		scanning = true;
		boolean all = open || looks > 0;
		if (all) looks--;
		List<String> off = Gates.off();
		ask(() -> new Scan(library.scan(), all ? OwnThreads.of(off) : null), found -> {
			items = found.items();
			names = items.stream().flatMap(item -> item.about().names().stream()).collect(Collectors.toSet());
			if (found.threads() != null) compare(found.threads());
			refresh();
			if (installer.step().isEmpty()) greet();
		}, problem -> say(problem, Tone.BAD)).whenComplete((done, problem) -> {
			scanning = false;
			nextScan = System.nanoTime() + (open ? 2 : 5) * SECOND;
		});
	}

	/** Most threads end soon after their mod went off, so only those that are there twice count. */
	private void compare(Map<String, List<String>> found) {
		threads = found.entrySet().stream().filter(mod -> before.containsKey(mod.getKey())).collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
		before = found;
		threads.keySet().forEach(id -> keep(() -> changes.keepOut(id)));
	}

	/** Tells about jars somebody has put into the folder. */
	private void greet() {
		for (Mod mod : mods) {
			if (mod.item().jar() == null || !seen.add(mod.item().jar()) || !scanned || mod.state() != State.NEW) continue;
			say(mod.name() + " is in your mods folder", Tone.PLAIN, "Add now", () -> turn(mod));
			if (!open) game.tell(mod.name() + " is new in your mods folder. Open LiveMods to add it.");
		}
		scanned = true;
	}

	/** Looks for newer versions. */
	private void check() {
		checking = true;
		ask(() -> library.updates(modrinth, game.version()), found -> {
			updates = found;
			refresh();
		}, problem -> say("No updates: " + problem, Tone.WARNING)).whenComplete((done, problem) -> {
			checking = false;
			nextCheck = System.nanoTime() + UPDATES_LAST;
		});
	}

	boolean isChecking() {
		return checking;
	}

	void checkNow() {
		nextCheck = System.nanoTime();
	}

	/** Which projects the player has, as far as Modrinth knows. */
	void askForProjects() {
		ask(() -> library.projects(modrinth), found -> projects = found, problem -> { });
	}

	boolean has(Project project) {
		return installed.contains(project.id()) || projects.contains(project.id());
	}

	/** Looks at the switches again. */
	private void refresh() {
		show(items.stream().map(this::mod).toList());
	}

	void show(List<Mod> mods) {
		this.mods = mods;
	}

	List<Mod> mods() {
		return mods;
	}

	private Mod mod(Item item) {
		String id = item.id();
		boolean leaves = item.jar() != null && changes.isLeaving(item.jar());
		if (item.place() != Place.LOADED) {
			State state = item.problem() != null ? State.BROKEN : leaves ? State.REMOVED : item.place() == Place.STORED ? State.STORED
					: changes.isExpected(item.jar()) ? State.LATER : State.NEW;
			return new Mod(item, state, state == State.LATER, 0, List.of(), null);
		}
		int open = HookRegistry.open(id).size();
		boolean runs = Gates.isOn(id);
		boolean on = changes.isWanted(id);
		List<String> running = runs ? List.of() : threads.getOrDefault(id, List.of());
		State state;
		if (changes.isUpdating(id)) state = State.UPDATING;
		else if (leaves) state = State.REMOVED;
		else if (!SwitchBoard.hasSwitch(id) || changes.isFixed(id)) state = State.ALWAYS;
		else if (on != runs) state = on ? State.COMING : State.GOING;
		else if (changes.isStuck(id)) state = State.STUCK;
		else if (on) state = open == 0 ? State.LIVE : State.RESTART;
		else state = open == 0 && running.isEmpty() ? State.OFF : State.PARTLY;
		return new Mod(item, state, state == State.REMOVED ? runs : on, open, running, state == State.UPDATING ? null : updates.get(id));
	}

	/** The menu is a part of the frame, and in the middle of one a mod may have started something that only it can end. */
	private void next(Runnable change) {
		game.main().execute(change);
	}

	/** On goes off, off goes on, and what does not run yet joins. */
	void turn(Mod mod) {
		switch (mod.state()) {
			case NEW -> bring(mod.item().jar().toString(), installer.join(mod.item().jar()));
			case STORED -> bring(mod.item().jar().toString(), installer.wake(mod.item().jar()));
			case LATER -> remove(mod);
			case REMOVED, BROKEN, ALWAYS -> { }
			default -> next(() -> changes.turn(mod.item().id(), !mod.on()).ifPresent(outcome -> {
				done(outcome);
				if (!outcome.missing().isEmpty()) say(mod.name() + (mod.on() ? " goes off" : " comes back") + " with a restart", Tone.WARNING, "Restart now", game::restart);
				else if (mod.on() && mod.open() > 0) say(mod.name() + " is off. Parts of it stay until a restart.", Tone.WARNING, "Restart now", game::restart);
			}));
		}
	}

	/** Mods that would go off with this one, without itself. */
	List<String> with(Mod mod) {
		if (mod.item().place() != Place.LOADED || !mod.on()) return List.of();
		return changes.offWith(mod.item().id()).stream().filter(id -> !id.equals(mod.item().id())).map(Desk::nameOf).sorted().toList();
	}

	boolean canRemove(Mod mod) {
		return mod.item().jar() != null && mod.state() != State.REMOVED && mod.state() != State.UPDATING && !mod.item().id().equals("livemods")
				&& (mod.item().place() != Place.LOADED || changes.jarOf(mod.item().id()).isPresent());
	}

	void remove(Mod mod) {
		next(() -> changes.remove(mod.item().id(), mod.item().jar()).ifPresent(outcome -> {
			done(outcome);
			say(mod.name() + " is removed", Tone.PLAIN, "Undo", this::undo);
		}));
	}

	void update(Mod mod) {
		bring(mod.item().id(), installer.install(modrinth, mod.update()));
	}

	long updates() {
		return mods.stream().filter(mod -> mod.update() != null).count();
	}

	void updateAll() {
		mods.stream().filter(mod -> mod.update() != null && !isBusy(mod.item().id())).forEach(this::update);
	}

	/** Mods, resource packs and shaders from the disk. */
	void drop(List<Path> files) {
		for (Path file : files) {
			String name = file.getFileName().toString();
			if (name.endsWith(".jar") || name.endsWith(".jar" + Changes.STORED)) bring(file.toString(), installer.copy(file));
			else if (name.endsWith(ModrinthPack.ENDING)) unpack(file);
			else if (Files.isDirectory(file)) load(file);
			else ask(() -> PackFile.copy(file, game.folder()), this::arrived, problem -> say(problem, Tone.BAD));
		}
	}

	private void bring(String key, CompletableFuture<Report> report) {
		busy.add(key);
		report.whenComplete((result, problem) -> {
			busy.remove(key);
			nextScan = System.nanoTime();
			if (problem != null) {
				say(Installer.reason(problem), Tone.BAD);
				return;
			}
			done(result.outcome());
			if (result.later() == null) runs(result);
			else if (result.retry() != null) {
				risky.put(result.retry(), result.later());
				say(result.mod() + " runs after a restart. " + result.later() + ".", Tone.WARNING, "Try live", () -> tryLive(result.retry()));
			} else say(result.mod() + " runs after a restart. " + result.later() + ".", Tone.WARNING, "Restart now", game::restart);
		});
	}

	private void runs(Report result) {
		if (result.outcome().change().on().stream().allMatch(id -> LateMods.skipped(id).isEmpty())) say(result.mod() + " is running", Tone.GOOD);
		else say(result.mod() + " is running. Parts of it wait for a restart.", Tone.GOOD, "Restart now", game::restart);
	}

	/** @return why this mod waits for a restart although the player can try it now, null if it does not */
	String risk(Mod mod) {
		return mod.state() == State.LATER ? risky.get(mod.item().jar()) : null;
	}

	/** Lets a mod join that has crashed the game before. */
	void tryLive(Path jar) {
		if (risky.remove(jar) != null) bring(jar.toString(), installer.tryLive(jar));
	}

	boolean isBusy(String key) {
		return busy.contains(key);
	}

	/** What is going on in the background, empty if nothing is. */
	String step() {
		return unpacking.isEmpty() ? installer.step() : unpacking;
	}

	List<Source> sources() {
		return sources.apply(settings.curseForgeKey());
	}

	void releases(Project project, Consumer<List<Release>> then, Consumer<String> failed) {
		ask(() -> source(project).releases(project, game.version()), then, failed);
	}

	private Source source(Project project) {
		return sources().stream().filter(source -> source.name().equals(project.source())).findFirst().orElse(modrinth);
	}

	/** @param wanted null for the best one */
	void install(Project project, Release wanted) {
		busy.add(project.id());
		Consumer<String> failed = problem -> {
			busy.remove(project.id());
			say(problem, Tone.BAD);
		};
		if (wanted != null) install(project, Optional.of(wanted), failed);
		else releases(project, found -> install(project, project.source().equals("GitHub") ? found.stream().findFirst() : Release.best(found), failed), failed);
	}

	private void install(Project project, Optional<Release> found, Consumer<String> failed) {
		if (found.isEmpty()) {
			failed.accept(project.name() + " has nothing for Minecraft " + game.version());
			return;
		}
		Release release = found.get();
		if (release.download() == null) {
			failed.accept("Its author only allows downloads on the page. Drop the file into the game.");
			game.browse(release.page());
		} else if (release.kind() == Kind.MOD) {
			CompletableFuture<Report> report = installer.install(source(project), release);
			report.thenRun(() -> installed.add(project.id()));
			bring(project.id(), report);
		} else {
			ask(() -> downloads.get(release, game.folder().resolve(PackFile.folder(release.kind()))), file -> {
				busy.remove(project.id());
				installed.add(project.id());
				arrived(new PackFile(release.kind(), file));
			}, failed);
		}
	}

	private void arrived(PackFile file) {
		String name = file.file().getFileName().toString();
		if (file.kind() == Kind.SHADER && !game.hasShaders()) {
			say(name + " is saved. Shaders need the mod Iris.", Tone.WARNING);
			return;
		}
		Pack pack = game.packs(file.kind()).stream().filter(one -> file.file().equals(one.file())).findFirst().orElse(null);
		if (pack == null) {
			say(name + " is not a pack the game can use", Tone.BAD);
			return;
		}
		turn(pack, true);
		say(pack.name() + " is on", Tone.GOOD);
	}

	void turn(Pack pack, boolean on) {
		next(() -> game.turn(pack, on));
	}

	/** What {@link #undo()} takes back, in a few words. Empty if there is nothing. */
	String last() {
		return changes.last().map(change -> switch (change.kind()) {
			case ON -> nameOf(change.mod()) + " on";
			case OFF -> nameOf(change.mod()) + " off";
			case ADD -> "Added " + nameOf(change.mod());
			case REMOVE -> "Removed " + nameOf(change.mod());
			case UPDATE -> "Updated " + nameOf(change.mod());
			case PROFILE -> "Profile " + change.mod();
		}).orElse("");
	}

	void undo() {
		String last = last();
		next(() -> changes.undo().ifPresent(outcome -> {
			done(outcome);
			nextScan = System.nanoTime();
			if (outcome.missing().isEmpty()) say("Taken back: " + last, Tone.PLAIN);
			else say("Taken back after a restart: " + last, Tone.WARNING, "Restart now", game::restart);
		}));
	}

	/** Whether something is only finished after a restart. */
	boolean needsRestart() {
		return mods.stream().anyMatch(mod -> switch (mod.state()) {
			case LATER, UPDATING, PARTLY, GOING, COMING -> true;
			case REMOVED -> mod.on();
			default -> false;
		});
	}

	private void done(Outcome outcome) {
		looks = 2;
		refresh();
		Change change = outcome.change();
		if (change.kind() == Change.Kind.ON || change.kind() == Change.Kind.OFF || change.kind() == Change.Kind.REMOVE) {
			tell("Also on: ", change.mod(), change.on());
			tell("Also off: ", change.mod(), change.off());
		}
		if (!outcome.problems().isEmpty()) say("Not everything worked: " + outcome.problems().get(0), Tone.BAD);
	}

	/** A message that also shows without the menu. */
	public void tell(String text) {
		game.tell(text);
	}

	private void tell(String what, String mod, List<String> moved) {
		String others = moved.stream().filter(id -> !id.equals(mod)).map(Desk::nameOf).sorted().collect(Collectors.joining(", "));
		if (!others.isEmpty()) say(what + others, Tone.PLAIN);
	}

	static String nameOf(String id) {
		return FabricLoader.getInstance().getModContainer(id).map(ModContainer::getMetadata).map(mod -> mod.getName()).orElse(id);
	}

	List<Profile> profiles() {
		return profiles.all();
	}

	/** What is on and off right now. Mods without a switch are in neither list. */
	private Profile now(String name) {
		Set<String> on = new LinkedHashSet<>();
		Set<String> off = new LinkedHashSet<>();
		for (Mod mod : mods) {
			if (mod.state() == State.STORED || mod.hasSwitch() && mod.item().place() == Place.LOADED) (mod.on() ? on : off).add(mod.item().id());
		}
		return new Profile(name, on, off, Set.of());
	}

	void save(String name) {
		Profile now = now(name);
		keep(() -> profiles.save(name, now.on(), now.off(), originsOf(name)));
		ask(library::hashes, hashes -> keep(() -> profiles.know(name, hashes)), problem -> say("Not saved where the mods come from: " + problem, Tone.WARNING));
		say("Saved " + name + " with " + now.on().size() + " mods on", Tone.GOOD);
	}

	void delete(Profile profile) {
		keep(() -> profiles.delete(profile.name()));
		Path packs = packs();
		// what came out of a pack is only there for its profile
		profile.origins().values().stream().filter(origin -> origin.file() != null).map(origin -> Path.of(origin.file()).getParent()).filter(folder -> packs.equals(folder.getParent())).findFirst()
				.ifPresent(folder -> ask(() -> clear(folder), done -> { }, problem -> { }));
	}

	private static Void clear(Path folder) throws IOException {
		if (!Files.isDirectory(folder)) return null;
		try (Stream<Path> files = Files.walk(folder)) {
			for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
		}
		return null;
	}

	private Path packs() {
		return game.folder().toAbsolutePath().normalize().resolve("livemods/packs");
	}

	private Map<String, Origin> originsOf(String name) {
		return profiles().stream().filter(profile -> profile.name().equals(name)).findFirst().map(Profile::origins).orElse(Map.of());
	}

	/** Makes a profile out of the mods of another launcher and turns it on. The files there stay as they are. */
	void load(Path folder) {
		Path mods = Files.isDirectory(folder.resolve("mods")) ? folder.resolve("mods") : folder;
		Path parent = mods.toAbsolutePath().normalize().getParent();
		boolean isInGame = parent != null && parent.getFileName() != null && parent.getFileName().toString().matches("\\.?minecraft") && parent.getParent() != null;
		Path named = mods != folder || mods.endsWith("mods") ? isInGame ? parent.getParent() : parent : mods;
		load(mods, named == null || named.getFileName() == null ? "Mods" : named.getFileName().toString());
	}

	void load(Path mods, String name) {
		ask(() -> Library.read(mods), found -> {
			if (found.on().isEmpty()) {
				say("There are no Fabric mods in " + name, Tone.WARNING);
				return;
			}
			if (!found.strange().isEmpty()) say("No Fabric mods: " + String.join(", ", found.strange()), Tone.WARNING);
			String free = freeName(name, mods.toAbsolutePath().normalize());
			Profile now = now(free);
			Set<String> off = new LinkedHashSet<>(found.off());
			off.addAll(now.on());
			off.addAll(now.off());
			off.removeAll(found.on().keySet());
			keep(() -> profiles.save(free, new LinkedHashSet<>(found.on().keySet()), off, found.on()));
			profiles().stream().filter(profile -> profile.name().equals(free)).findFirst().ifPresent(this::apply);
		}, problem -> say(problem, Tone.BAD));
	}

	/** A profile the player has made is not replaced by one that only has the same name. */
	private String freeName(String name, Path mods) {
		String free = name;
		for (int i = 2; ; i++) {
			String wanted = free;
			Optional<Profile> twin = profiles().stream().filter(profile -> profile.name().equals(wanted)).findFirst();
			if (twin.isEmpty() || twin.get().origins().values().stream().anyMatch(origin -> origin.file() != null && mods.equals(Path.of(origin.file()).getParent()))) return free;
			free = name + " " + i;
		}
	}

	private void unpack(Path pack) {
		if (!unpacking.isEmpty()) {
			say("One pack after the other, please", Tone.WARNING);
			return;
		}
		unpacking = "Opening " + pack.getFileName();
		ask(() -> {
			String name = ModrinthPack.name(pack);
			Path mods = packs().resolve(name.replaceAll("[^\\p{L}\\p{N}_-]+", "_"));
			ModrinthPack.unpack(pack, mods, game.folder(), downloads::get, step -> unpacking = step);
			return Map.entry(mods, name);
		}, found -> {
			unpacking = "";
			load(found.getKey(), found.getValue());
		}, problem -> {
			unpacking = "";
			say(problem, Tone.BAD);
		});
	}

	/** Mods this profile wants on and that are not here. */
	List<String> missing(Profile profile) {
		return profile.on().stream().filter(id -> !names.contains(id) && !FabricLoader.getInstance().isModLoaded(id)).toList();
	}

	/** They join the running game. */
	private void gather(Profile profile) {
		List<String> missing = missing(profile);
		String key = "profile:" + profile.name();
		if (missing.isEmpty() || !busy.add(key)) return;
		List<Wanted> wanted = missing.stream().map(id -> {
			Origin origin = profile.origins().get(id);
			return new Wanted(id, origin == null ? null : origin.sha1(), origin == null || origin.file() == null ? null : Path.of(origin.file()));
		}).toList();
		installer.gather(sources().get(0), wanted).whenComplete((arrival, problem) -> {
			busy.remove(key);
			nextScan = System.nanoTime();
			if (problem != null) say(Installer.reason(problem), Tone.BAD);
			else arrived(profile, missing, arrival);
		});
	}

	private void arrived(Profile profile, List<String> missing, Arrival arrival) {
		arrival.reports().forEach(report -> done(report.outcome()));
		long live = missing.stream().filter(id -> FabricLoader.getInstance().isModLoaded(id)).count();
		if (live > 0) say(profile.name() + ": " + live + (live == 1 ? " mod" : " mods") + " came into the game", Tone.GOOD);
		List<Report> late = arrival.reports().stream().filter(report -> report.later() != null).toList();
		if (!late.isEmpty()) say("Some mods of " + profile.name() + " run after a restart. " + late.get(0).later() + ".", Tone.WARNING, "Restart now", game::restart);
		if (!arrival.problems().isEmpty()) {
			int more = arrival.problems().size() - 1;
			say(arrival.problems().get(0) + (more == 0 ? "" : ", and " + more + " more did not come"), Tone.BAD);
		}
		if (!open) game.tell(profile.name() + ": " + live + " of " + missing.size() + " missing mods are in the game");
	}

	void setServer(Profile profile, String address, boolean on) {
		keep(() -> profiles.setServer(profile.name(), address, on));
	}

	/** Whether everything is the way this profile wants it. */
	boolean isActive(Profile profile) {
		return missing(profile).isEmpty() && mods.stream().filter(mod -> mod.item().place() != Place.WAITING)
				.allMatch(mod -> mod.on() ? !profile.off().contains(mod.item().id()) : !profile.on().contains(mod.item().id()));
	}

	void apply(Profile profile) {
		next(() -> {
			int count = change(profile);
			int missing = missing(profile).size();
			gather(profile);
			if (missing > 0) {
				say(profile.name() + " needs " + missing + (missing == 1 ? " more mod" : " more mods") + ", they are coming", Tone.PLAIN);
				return;
			}
			say(count == 0 ? profile.name() + " is on already" : profile.name() + " is on, " + count + (count == 1 ? " mod" : " mods") + " changed", Tone.GOOD, count == 0 ? null : "Undo", this::undo);
		});
	}

	private int change(Profile profile) {
		Optional<Outcome> outcome = changes.profile(profile.name(), profile.on(), profile.off());
		outcome.ifPresent(this::done);
		for (Mod mod : mods) {
			if ((mod.state() == State.STORED || mod.state() == State.NEW) && profile.on().contains(mod.item().id())) turn(mod);
		}
		return outcome.map(all -> all.change().on().size() + all.change().off().size()).orElse(0);
	}

	/** The player is about to join a server. */
	public void joins(String address) {
		joining = started ? null : address;
		if (!started) return;
		keep(() -> profiles.joins(address, now("before")).filter(profile -> !isActive(profile)).ifPresent(profile -> {
			change(profile);
			gather(profile);
			game.tell("Profile " + profile.name() + " is on");
		}));
	}

	/** The player has left the server. */
	public void leaves() {
		if (started) keep(() -> profiles.leaves().ifPresent(this::change));
	}

	interface Step {
		void run() throws IOException;
	}

	/** Runs something that ends up in a file. */
	void keep(Step step) {
		try {
			step.run();
		} catch (IOException e) {
			say("Not saved: " + Installer.reason(e), Tone.BAD);
		}
	}

	void browse(URI page) {
		game.browse(page);
	}

	List<Toast> toasts() {
		return List.copyOf(toasts);
	}

	void say(String text, Tone tone) {
		say(text, tone, null, null);
	}

	void say(String text, Tone tone, String action, Runnable run) {
		toasts.removeIf(toast -> toast.text().equals(text));
		toasts.add(new Toast(text, tone, System.nanoTime() + (action == null ? 5 : 9) * SECOND, action, run));
		if (toasts.size() > 4) toasts.remove(0);
	}

	void dismiss(Toast toast) {
		toasts.remove(toast);
	}

	/** Does something in the background, the answer comes back here. */
	<T> CompletableFuture<Void> ask(Work<T> work, Consumer<T> then, Consumer<String> failed) {
		return CompletableFuture.supplyAsync(() -> {
			try {
				return work.run();
			} catch (IOException e) {
				throw new CompletionException(e);
			}
		}, game.background()).handleAsync((result, problem) -> {
			if (problem == null) then.accept(result);
			else failed.accept(Installer.reason(problem));
			return null;
		}, game.main());
	}
}
