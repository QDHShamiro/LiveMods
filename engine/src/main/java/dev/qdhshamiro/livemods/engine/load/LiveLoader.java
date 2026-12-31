package dev.qdhshamiro.livemods.engine.load;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.boost.LateMods;
import dev.qdhshamiro.livemods.engine.boost.LateTweaks;
import dev.qdhshamiro.livemods.engine.boost.MixinFile;
import dev.qdhshamiro.livemods.engine.boost.NotLiveException;
import dev.qdhshamiro.livemods.engine.boot.AlwaysOn;
import dev.qdhshamiro.livemods.engine.boot.LiveEngine;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.FormattedException;
import net.fabricmc.loader.impl.ModContainerImpl;
import net.fabricmc.loader.impl.discovery.DirectoryModCandidateFinder;
import net.fabricmc.loader.impl.discovery.ModCandidateImpl;
import net.fabricmc.loader.impl.discovery.ModDiscoverer;
import net.fabricmc.loader.impl.discovery.ModResolutionException;
import net.fabricmc.loader.impl.discovery.ModResolver;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.fabricmc.loader.impl.launch.MappingConfiguration;
import net.fabricmc.loader.impl.metadata.DependencyOverrides;
import net.fabricmc.loader.impl.metadata.EntrypointMetadata;
import net.fabricmc.loader.impl.metadata.LoaderModMetadata;
import net.fabricmc.loader.impl.metadata.VersionOverrides;

/**
 * Brings new mods into the running game. The loader itself decides whether they fit, the same way it would at the next
 * start. Their classes come from a copy, so the files in the folder for mods stay free. A mod that runs already can be
 * replaced by another one of the same id, whose classes get other names then, see {@link Renamer}.
 */
public final class LiveLoader {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final String KOTLIN = "fabric-language-kotlin";
	/** What mods do before the game starts, but only for the start itself. */
	static final Set<String> ONLY_FOR_THE_START = Set.of(
			// a window for errors that come up before the game has one
			"me.shedaniel.errornotifier.fabric.ErrorNotifierFabric",
			// loads the settings on servers, a client does that later
			"com.illusivesoulworks.spectrelib.SpectrePreLaunchFabricMod");
	/** Chunks that are loaded already are lost to these, so the world crashes sooner or later. */
	private static final Set<String> CHUNKS = Set.of("c2me-rewrites-chunk-system");
	/** These keep the light of a world in their own way from the moment it opens. They can only join while none is open. */
	private static final Set<String> LIGHT = Set.of("scalablelux");
	private static volatile BooleanSupplier world = () -> false;
	/** Under a name with this end mods tell what changes classes before the game starts, with a copy of the library Fabric-ASM. */
	private static final String EARLY = ":early_risers";
	/** FrozenLib asks here for new kinds of creatures and Sound Categories for new sliders. Both are constants of the game. */
	private static final List<String> CONSTANTS = List.of("frozenlib:mob_categories", "sound-categories");
	/** What brings mods of its own into the loader before the game starts. Nobody can check and switch those. */
	private static final Set<String> LOADERS = Set.of("gg.essential.loader.stage0.EssentialSetupPreLaunch");
	/** Under this name mods list their components. The library builds one class for all of them, the first time somebody needs it. */
	private static final String COMPONENTS = "cardinal-components";
	/** Nothing leaves the class path, not even after a mod that could not join. */
	private static final Map<String, Path> ON_CLASS_PATH = new HashMap<>();
	/** Classes that a newer copy has under other names, by the names that mods ask for. */
	private static final Map<String, String> MOVED = new ConcurrentHashMap<>();
	/** Classes of replaced mods under the names that other mods would ask for. */
	private static final Set<String> REPLACED = ConcurrentHashMap.newKeySet();

	private final Path copies;

	/** @param game folder of the game */
	public LiveLoader(Path game) {
		copies = game.resolve("livemods/live");
	}

	/** Whether new mods have their first moment right now. What they register then comes later than the game expects. */
	public static boolean isStarting() {
		return Start.isRunning();
	}

	/** Only while mods start: the step runs once when all of them have started, also if one of them failed. The newest step is the first. */
	public static void afterStart(Runnable step) {
		Start.after(step);
	}

	/**
	 * For what new mods do later, but would have done at the start of the game: the game takes what they bring in this step
	 * like in their first moment.
	 *
	 * @throws IllegalStateException if something did not end well
	 */
	public static void whileStarting(Runnable step) {
		Start.during(step);
	}

	/** Deletes the copies of the last time. Only for the start of the game, before anybody joins. */
	public void clean() {
		if (!Files.isDirectory(copies)) return;
		try (Stream<Path> all = Files.walk(copies)) {
			for (Path file : all.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
		} catch (IOException e) {
			LOG.warn("Old copies of mods stay in {}, another game may be using them: {}", copies, e.toString());
		}
	}

	/** Like {@link #look}, but a mod that runs already makes room for the one in the jar, be it another version or the same. */
	public synchronized NewMods lookAgain(Collection<Path> jars) throws NotLiveException {
		return look(jars, true);
	}

	/**
	 * Finds out whether these mods can join. Takes a moment and changes nothing, so it can run on any thread.
	 *
	 * @throws NotLiveException if they need a restart or do not fit at all
	 */
	public synchronized NewMods look(Collection<Path> jars) throws NotLiveException {
		return look(jars, false);
	}

	private NewMods look(Collection<Path> jars, boolean again) throws NotLiveException {
		if (LiveEngine.problem() != null) throw new NotLiveException("Live switching does not work with this Fabric Loader");
		MappingConfiguration names = FabricLauncherBase.getLauncher().getMappingConfiguration();
		if (!names.getRuntimeNamespace().equals(names.getDefaultModDistributionNamespace())) throw new NotLiveException("Mods cannot join in a development environment");
		List<ModContainer> loaded = List.copyOf(FabricLoader.getInstance().getAllMods());
		try {
			Set<String> beside = newerLibraries(jars, loaded);
			Resolved resolved = resolve(jars, loaded, again, beside);
			// a jar inside is newer than what runs, so it comes as a second copy
			if (!resolved.brought().isEmpty()) {
				beside.addAll(resolved.brought());
				resolved = resolve(jars, loaded, again, beside);
				if (!resolved.brought().isEmpty()) throw bringsAgain(resolved.brought().iterator().next());
			}
			List<ModContainerImpl> mods = new ArrayList<>();
			for (ModCandidateImpl mod : resolved.added()) {
				if (!mod.hasPath()) mod.setPaths(List.of(mod.copyToDir(copies.resolve("inner"), false)));
				mods.add(new ModContainerImpl(mod));
			}
			check(mods);
			checkReplaced(resolved.gone(), mods, loaded);
			StandIn.check(mods, resolved.gone(), loaded);
			List<MixinFile> mixins = new ArrayList<>();
			for (ModContainerImpl mod : mods) {
				for (String file : mod.getMetadata().getMixinConfigs(FabricLoader.getInstance().getEnvironmentType())) {
					mixins.add(new MixinFile(file, mod.getMetadata().getId(), LoaderAccess.mixinVersion(mod)));
				}
			}
			return new NewMods(List.copyOf(jars), mods, mixins, loaded, resolved.gone(), resolved.beside(), resolved.renamed(), resolved.moved());
		} catch (IOException e) {
			throw new NotLiveException("Its files cannot be read", e);
		} catch (ReflectiveOperationException | LinkageError e) {
			throw unknownLoader(e);
		}
	}

	private static NotLiveException bringsAgain(String id) {
		String name = FabricLoader.getInstance().getModContainer(id).map(mod -> mod.getMetadata().getName()).orElse(id);
		return new NotLiveException("It brings another version of " + name + ", which needs a restart");
	}

	private static NotLiveException unknownLoader(Throwable problem) {
		return new NotLiveException("Mods cannot join with this version of Fabric Loader", problem);
	}

	/**
	 * @param added   the new mods, with those inside their jars that are needed
	 * @param gone    running mods that new ones replace
	 * @param beside  running mods that stay while a newer copy comes
	 * @param brought ids that run already, but the loader wants a newer one from a jar inside
	 * @param renamed ids whose classes have other names than in their files
	 * @param moved   the new names of classes
	 */
	private record Resolved(List<ModCandidateImpl> added, List<ModContainerImpl> gone, List<ModContainerImpl> beside, Set<String> brought, Set<String> renamed,
			Map<String, String> moved) {
	}

	private static Map<String, ModContainer> running(List<ModContainer> loaded) {
		Map<String, ModContainer> running = new HashMap<>();
		for (ModContainer mod : loaded) if (!isBuiltIn(mod.getMetadata().getType())) running.put(mod.getMetadata().getId(), mod);
		return running;
	}

	/**
	 * Libraries that cannot make room, because others have them or call them. A newer version of one of them can still
	 * come: those who run keep the old one, whoever joins from now on gets the new one.
	 */
	private static Set<String> newerLibraries(Collection<Path> jars, List<ModContainer> loaded) throws IOException {
		Map<String, ModContainer> running = running(loaded);
		Set<String> found = new LinkedHashSet<>();
		for (Path jar : jars) {
			List<Arrivals.Packed> packed = Arrivals.packed(Files.readAllBytes(jar));
			if (packed.isEmpty()) continue;
			ModContainer mod = running.get(packed.get(0).id());
			if (mod != null && Arrivals.isNewer(packed.get(0).version(), mod.getMetadata().getVersion()) && canComeTwice(mod) && isNeeded(mod, loaded)) {
				found.add(mod.getMetadata().getId());
			}
		}
		return found;
	}

	private static boolean canComeTwice(ModContainer mod) {
		return !AlwaysOn.isByName(mod.getMetadata().getId()) && mod.getMetadata() instanceof LoaderModMetadata about && about.getLanguageAdapterDefinitions().isEmpty();
	}

	/** Whether another mod brought it along or calls its code. */
	private static boolean isNeeded(ModContainer library, List<ModContainer> loaded) throws IOException {
		if (library.getContainingMod().isPresent()) return true;
		Set<String> classes = Users.classes(library);
		if (classes.isEmpty()) return false;
		for (ModContainer other : loaded) {
			String id = other.getMetadata().getId();
			if (other != library && !isBuiltIn(other.getMetadata().getType()) && !AlwaysOn.isByName(id) && Users.uses(other, classes)) {
				return true;
			}
		}
		return false;
	}

	private Resolved resolve(Collection<Path> jars, List<ModContainer> loaded, boolean again, Set<String> beside)
			throws IOException, NotLiveException, ReflectiveOperationException {
		Map<String, ModContainer> running = running(loaded);
		Map<String, ModContainer> twice = new HashMap<>(running);
		// without asking for it, only a newer library comes again
		if (!again) twice.keySet().retainAll(beside);
		Arrivals arrivals = new Arrivals(copies, twice, running.keySet(), ON_CLASS_PATH, beside);
		Map<String, Set<ModCandidateImpl>> otherSide = new HashMap<>();
		List<ModCandidateImpl> all = discover(arrivals, jars, otherSide);
		Set<String> coming = new LinkedHashSet<>(arrivals.replaced);
		coming.addAll(arrivals.beside);
		// what stays as it is, is shared with the new ones
		if (!coming.isEmpty()) all.removeIf(found -> !found.isRoot() && running.containsKey(found.getId()) && !coming.contains(found.getId()));
		Set<ModCandidateImpl> old = Collections.newSetFromMap(new IdentityHashMap<>());
		List<ModContainerImpl> gone = new ArrayList<>();
		List<ModContainerImpl> stay = new ArrayList<>();
		for (ModContainer mod : running.values()) {
			String id = mod.getMetadata().getId();
			if (arrivals.beside.contains(id)) {
				stay.add((ModContainerImpl) mod);
				continue;
			}
			if (!again) checkNotRunning(mod, all);
			if (arrivals.replaced.contains(id)) gone.add((ModContainerImpl) mod);
			else old.add(LoaderAccess.candidate((ModContainerImpl) mod));
		}
		all.addAll(old);

		List<ModCandidateImpl> added = new ArrayList<>();
		try {
			for (ModCandidateImpl mod : ModResolver.resolve(all, FabricLoader.getInstance().getEnvironmentType(), otherSide)) {
				if (!mod.isBuiltin() && !isBuiltIn(mod.getMetadata().getType()) && !old.contains(mod)) added.add(mod);
			}
		} catch (ModResolutionException | FormattedException e) {
			throw NotLiveException.never(shorten(e.getMessage()), e);
		}
		Set<String> leaving = new HashSet<>(coming);
		gone.forEach(mod -> leaving.addAll(mod.getMetadata().getProvides()));
		stay.forEach(mod -> leaving.addAll(mod.getMetadata().getProvides()));
		Set<String> brought = new LinkedHashSet<>();
		for (ModCandidateImpl mod : added) {
			if (isStaying(mod.getId(), leaving)) {
				ModContainer twin = running.get(mod.getId());
				if (twin == null || !canComeTwice(twin) || mod.getVersion().compareTo(twin.getMetadata().getVersion()) <= 0) {
					throw new NotLiveException("It brings another version of " + mod.getMetadata().getName() + ", which needs a restart");
				}
				brought.add(mod.getId());
				continue;
			}
			for (String name : mod.getProvides()) {
				if (isStaying(name, leaving)) throw new NotLiveException(mod.getMetadata().getName() + " replaces " + name + ", which needs a restart");
			}
		}
		return new Resolved(added, List.copyOf(gone), List.copyOf(stay), brought, Set.copyOf(arrivals.renamed), Map.copyOf(arrivals.names));
	}

	/** Nothing gets replaced without asking for it. */
	private static void checkNotRunning(ModContainer mod, List<ModCandidateImpl> found) throws NotLiveException {
		for (ModCandidateImpl one : found) {
			if (!one.isRoot() || !one.getId().equals(mod.getMetadata().getId())) continue;
			String running = mod.getMetadata().getName() + " " + mod.getMetadata().getVersion() + " is running already";
			int order = one.getVersion().compareTo(mod.getMetadata().getVersion());
			if (order == 0) throw NotLiveException.never(running, null);
			if (order < 0) throw NotLiveException.never(running + ", which is newer than " + one.getVersion(), null);
			throw new NotLiveException(running + ", changing to " + one.getVersion() + " needs a restart");
		}
	}

	private static boolean isStaying(String name, Set<String> leaving) {
		return FabricLoader.getInstance().isModLoaded(name) && !leaving.contains(name);
	}

	/** An old copy has to be out of the way completely, or both of them run. */
	private static void checkReplaced(List<ModContainerImpl> gone, List<ModContainerImpl> mods, List<ModContainer> loaded) throws IOException, NotLiveException {
		Set<String> ids = new HashSet<>();
		gone.forEach(mod -> ids.add(mod.getMetadata().getId()));
		Set<String> classes = new HashSet<>();
		for (ModContainerImpl mod : gone) {
			String id = mod.getMetadata().getId();
			String name = mod.getMetadata().getName();
			if (AlwaysOn.MODS.test(id) || HookRegistry.isStuck(id) || !HookRegistry.open(id).isEmpty()) {
				throw new NotLiveException(name + " cannot be switched off completely, changing it needs a restart");
			}
			if (!mod.getMetadata().getLanguageAdapterDefinitions().isEmpty()) throw new NotLiveException(name + " brings a language, changing it needs a restart");
			classes.addAll(Users.classes(mod));
		}
		for (ModContainer other : loaded) {
			String id = other.getMetadata().getId();
			if (classes.isEmpty() || isBuiltIn(other.getMetadata().getType()) || ids.contains(id) || AlwaysOn.isByName(id)) continue;
			if (Users.uses(other, classes)) {
				throw new NotLiveException(other.getMetadata().getName() + " uses the code of " + gone.get(0).getMetadata().getName() + ", changing it needs a restart");
			}
		}
		for (ModContainerImpl mod : mods) {
			if (!ids.contains(mod.getMetadata().getId()) && !REPLACED.isEmpty() && Users.uses(mod, REPLACED)) {
				throw new NotLiveException(mod.getMetadata().getName() + " uses the code of a mod that was replaced, it needs a restart");
			}
		}
	}

	/** The loader first says what one could do about it, in many lines. The reasons are the last list. */
	private static String shorten(String message) {
		List<String> reasons = new ArrayList<>();
		for (String line : message.split("\\R")) {
			if (line.startsWith("\t")) reasons.add(line.strip().replaceFirst("^- ", ""));
			else reasons.clear();
		}
		return reasons.isEmpty() ? message : String.join("\n", reasons);
	}

	private static boolean isBuiltIn(String type) {
		return type.equals("builtin");
	}

	private List<ModCandidateImpl> discover(Arrivals arrivals, Collection<Path> jars, Map<String, Set<ModCandidateImpl>> otherSide)
			throws IOException, NotLiveException, ReflectiveOperationException {
		Map<Path, Path> originals = arrivals.copy(jars, MOVED);
		ModDiscoverer discoverer = new ModDiscoverer(new VersionOverrides(), new DependencyOverrides(FabricLoader.getInstance().getConfigDir()));
		for (Path copy : originals.keySet()) discoverer.addCandidateFinder(new DirectoryModCandidateFinder(copy.getParent(), false));
		List<ModCandidateImpl> found;
		try {
			found = discoverer.discoverMods(FabricLoaderImpl.INSTANCE, otherSide);
		} catch (ModResolutionException | FormattedException e) {
			throw NotLiveException.never("It is damaged or not made for this Fabric Loader", e);
		}
		if (!discoverer.getNonFabricMods().isEmpty()) throw NotLiveException.never(originals.get(discoverer.getNonFabricMods().get(0)).getFileName() + " is not a Fabric mod", null);
		for (Map.Entry<Path, Path> each : originals.entrySet()) {
			ModCandidateImpl mod = found.stream().filter(one -> one.isRoot() && !one.isBuiltin() && one.getPaths().contains(each.getKey())).findFirst()
					.orElseThrow(() -> NotLiveException.never(each.getValue().getFileName() + " is only for servers", null));
			LoaderAccess.setOrigin(mod, each.getValue());
		}
		return found;
	}

	/** @param open tells whether the player is in a world, from any thread */
	public static void knowWorld(BooleanSupplier open) {
		world = open;
	}

	/** What the loader would accept at the start, but not later. */
	private static void check(List<ModContainerImpl> mods) throws NotLiveException, ReflectiveOperationException {
		Set<String> languages = new HashSet<>(LoaderAccess.adapters().keySet());
		for (ModContainerImpl mod : mods) {
			for (String language : mod.getMetadata().getLanguageAdapterDefinitions().keySet()) {
				if (!languages.add(language)) throw new NotLiveException("It brings the language " + language + " again");
			}
		}
		for (ModContainerImpl mod : mods) {
			LoaderModMetadata about = mod.getMetadata();
			if (AlwaysOn.isByName(about.getId()) && !about.getId().equals(KOTLIN)) throw new NotLiveException(about.getName() + " only works from the start of the game");
			if (CHUNKS.contains(about.getId())) throw new NotLiveException(about.getName() + " replaces how the game keeps its chunks, which would crash an open world");
			if (LIGHT.contains(about.getId()) && world.getAsBoolean()) throw new NotLiveException(about.getName() + " replaces the light of a world, which does not work in an open one");
			if (about.getEntrypoints("preLaunch").stream().anyMatch(entry -> LOADERS.contains(entry.getValue()))) throw new NotLiveException(about.getName() + " has to run before the game starts");
			if (about.containsCustomValue(COMPONENTS) && FabricLoader.getInstance().isModLoaded(COMPONENTS + "-base")) throw new NotLiveException(about.getName() + " adds components, which only works from the start");
			if (addsConstants(mod)) throw new NotLiveException(about.getName() + " adds values to lists of the game, which only works at the start");
			if (hasModules(mod)) throw new NotLiveException(about.getName() + " adds its things through Kiwi, which only works at the start");
			if (!about.getOldInitializers().isEmpty()) throw new NotLiveException(about.getName() + " is made for a very old Fabric Loader");
			for (String key : about.getEntrypointKeys()) {
				for (var entry : about.getEntrypoints(key)) {
					if (!languages.contains(entry.getAdapter())) throw new NotLiveException(about.getName() + " needs the language " + entry.getAdapter());
				}
			}
		}
	}

	/** Kiwi fills the lists of the game when the start is almost over, and it looks for mods only once. */
	private static boolean hasModules(ModContainerImpl mod) {
		String id = mod.getMetadata().getId();
		Path file = id.equals("kiwi") ? null : mod.findPath(id + ".kiwi.yaml").orElse(null);
		if (file == null) return false;
		try (Stream<String> lines = Files.lines(file)) {
			return lines.anyMatch(line -> line.startsWith("modules:"));
		} catch (IOException | UncheckedIOException e) {
			LOG.debug("{} cannot be read", file, e);
			return true;
		}
	}

	/** Only what adds constants to an enum comes too late, the rest of such code mostly has a class to itself. */
	private static boolean addsConstants(ModContainerImpl mod) {
		LoaderModMetadata about = mod.getMetadata();
		if (CONSTANTS.stream().anyMatch(key -> !about.getEntrypoints(key).isEmpty())) return true;
		List<EntrypointMetadata> early = about.getEntrypointKeys().stream().filter(key -> key.endsWith(EARLY)).flatMap(key -> about.getEntrypoints(key).stream()).toList();
		for (EntrypointMetadata entry : early) {
			Path file = mod.findPath(entry.getValue().replace('.', '/') + ".class").orElse(null);
			if (file == null) continue;
			try {
				if (new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1).contains("enumBuilder")) return true;
			} catch (IOException e) {
				LOG.debug("{} cannot be read", file, e);
			}
		}
		return false;
	}

	/**
	 * Lets the mods in. Has to run on the main thread between two ticks.
	 *
	 * @throws NotLiveException if they need a restart. Then nothing has changed
	 */
	public Joined join(NewMods found) throws NotLiveException {
		NewMods fresh = found.loaded().equals(List.copyOf(FabricLoader.getInstance().getAllMods())) ? found : look(found.jars(), !found.gone().isEmpty());
		long start = System.nanoTime();
		String kept = SwitchBoard.whyKept(fresh.gone().stream().map(mod -> mod.getMetadata().getId()).toList());
		if (kept != null) throw new NotLiveException(kept);
		LateTweaks tweaks = tweaks(fresh.mods());
		Set<String> classes = new HashSet<>();
		try {
			for (ModContainerImpl mod : fresh.gone()) classes.addAll(Users.classes(mod));
		} catch (IOException e) {
			throw new NotLiveException("Its files cannot be read", e);
		}
		List<Path> jars = addToClassPath(fresh);
		Replacement replacement = new Replacement(fresh.gone());
		StandIn standIn = new StandIn(fresh);
		Start first = new Start(fresh, jars);
		boolean isIn = false;
		try {
			replacement.start();
			standIn.leave();
			enter(fresh, jars, tweaks, first, standIn);
			isIn = true;
		} finally {
			if (!isIn) {
				standIn.undo();
				replacement.undo();
			}
		}
		REPLACED.addAll(classes);
		MOVED.putAll(fresh.moved());
		List<String> problems = replacement.clear();
		Joined joined = first.run(start);
		List<String> after = new ArrayList<>(problems);
		after.addAll(joined.problems());
		after.addAll(replacement.finish(joined.broken()));
		return new Joined(joined.on(), joined.broken(), joined.woken(), System.nanoTime() - start, List.copyOf(after));
	}

	private static LateTweaks tweaks(List<ModContainerImpl> mods) throws NotLiveException {
		LateTweaks tweaks = new LateTweaks();
		String names = FabricLauncherBase.getLauncher().getMappingConfiguration().getRuntimeNamespace();
		for (ModContainerImpl mod : mods) {
			String file = mod.getMetadata().getClassTweaker();
			if (file == null) continue;
			Path path = mod.findPath(file).orElseThrow(() -> new NotLiveException("Its file " + file + " is missing"));
			try {
				tweaks.read(Files.readAllBytes(path), names);
			} catch (IOException e) {
				throw new NotLiveException("Its file " + file + " cannot be read", e);
			}
		}
		return tweaks;
	}

	private static List<Path> addToClassPath(NewMods fresh) throws NotLiveException {
		List<ModContainerImpl> mods = fresh.mods();
		for (ModContainerImpl mod : mods) {
			String id = mod.getMetadata().getId();
			Path earlier = ON_CLASS_PATH.get(id);
			if (earlier != null && !fresh.renamed().contains(id) && !mod.getCodeSourcePaths().contains(earlier)) throw new NotLiveException("Another version of " + mod.getMetadata().getName() + " was tried before, this one needs a restart");
		}
		List<Path> jars = new ArrayList<>();
		for (ModContainerImpl mod : mods) {
			for (Path jar : mod.getCodeSourcePaths()) {
				FabricLauncherBase.getLauncher().addToClassPath(jar);
				ON_CLASS_PATH.put(mod.getMetadata().getId(), jar);
				jars.add(jar);
			}
		}
		return jars;
	}

	/** They stay off until they have started, because other threads already run into their mixins. */
	private static void enter(NewMods fresh, List<Path> jars, LateTweaks tweaks, Start start, StandIn standIn) throws NotLiveException {
		// a second copy shares the switch of the one that runs, which stays as it is
		Set<String> first = fresh.ids();
		fresh.beside().forEach(mod -> first.remove(mod.getMetadata().getId()));
		for (ModContainerImpl mod : fresh.mods()) {
			String id = mod.getMetadata().getId();
			boolean isFirst = first.contains(id);
			if (isFirst) AlwaysOn.MODS.joins(id);
			mod.getCodeSourcePaths().forEach(jar -> ModOwners.add(jar, mod.getMetadata()));
			if (isFirst && !AlwaysOn.MODS.test(id)) Gates.set(id, false);
		}
		Runnable forget = () -> { };
		boolean isIn = false;
		try {
			forget = LoaderAccess.register(fresh.mods(), fresh.gone(), fresh.beside());
			start.open();
			SwitchBoard.joining();
			LateMods.join(fresh.mixins(), jars, tweaks, standIn.mixins());
			isIn = true;
			standIn.free();
		} catch (ReflectiveOperationException e) {
			throw unknownLoader(e);
		} finally {
			if (!isIn) {
				start.close();
				forget.run();
				first.forEach(AlwaysOn.MODS::leaves);
			}
		}
	}
}
