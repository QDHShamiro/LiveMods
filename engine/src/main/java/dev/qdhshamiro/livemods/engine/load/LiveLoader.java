package dev.qdhshamiro.livemods.engine.load;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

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
import net.fabricmc.loader.impl.metadata.LoaderModMetadata;
import net.fabricmc.loader.impl.metadata.VersionOverrides;
import net.fabricmc.loader.impl.util.LoaderUtil;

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
	/** What brings mods of its own into the loader before the game starts. Nobody can check and switch those. */
	private static final Set<String> LOADERS = Set.of("gg.essential.loader.stage0.EssentialSetupPreLaunch");
	/** Under this name mods list their components. The library builds one class for all of them, the first time somebody needs it. */
	private static final String COMPONENTS = "cardinal-components";
	/** Nothing leaves the class path, not even after a mod that could not join. */
	private static final Map<String, Path> ON_CLASS_PATH = new HashMap<>();
	/** The folder of a copy with other class names ends like this, with a number behind it. */
	private static final String RENAMED = "-lm";
	private static final AtomicInteger NUMBER = new AtomicInteger(1);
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
			List<ModContainerImpl> mods = new ArrayList<>();
			List<ModContainerImpl> gone = new ArrayList<>();
			for (ModCandidateImpl mod : resolve(jars, loaded, gone, again)) {
				if (!mod.hasPath()) mod.setPaths(List.of(mod.copyToDir(copies.resolve("inner"), false)));
				mods.add(new ModContainerImpl(mod));
			}
			check(mods);
			checkReplaced(gone, mods, loaded);
			StandIn.check(mods, gone, loaded);
			List<MixinFile> mixins = new ArrayList<>();
			for (ModContainerImpl mod : mods) {
				for (String file : mod.getMetadata().getMixinConfigs(FabricLoader.getInstance().getEnvironmentType())) {
					mixins.add(new MixinFile(file, mod.getMetadata().getId(), LoaderAccess.mixinVersion(mod)));
				}
			}
			return new NewMods(List.copyOf(jars), mods, mixins, loaded, List.copyOf(gone));
		} catch (IOException e) {
			throw new NotLiveException("Its files cannot be read", e);
		} catch (ReflectiveOperationException | LinkageError e) {
			throw unknownLoader(e);
		}
	}

	private static NotLiveException unknownLoader(Throwable problem) {
		return new NotLiveException("Mods cannot join with this version of Fabric Loader", problem);
	}

	/**
	 * @param gone gets the running mods that the new ones replace
	 * @return the new mods, with those inside their jars that are needed
	 */
	private List<ModCandidateImpl> resolve(Collection<Path> jars, List<ModContainer> loaded, List<ModContainerImpl> gone, boolean again)
			throws IOException, NotLiveException, ReflectiveOperationException {
		Map<String, ModContainer> running = new HashMap<>();
		for (ModContainer mod : loaded) if (!isBuiltIn(mod.getMetadata().getType())) running.put(mod.getMetadata().getId(), mod);
		Map<String, Set<ModCandidateImpl>> otherSide = new HashMap<>();
		Set<String> replaced = new LinkedHashSet<>();
		List<ModCandidateImpl> all = discover(jars, otherSide, again ? running : Map.of(), replaced);
		// what stays as it is, is shared with the new ones
		if (!replaced.isEmpty()) all.removeIf(found -> !found.isRoot() && running.containsKey(found.getId()) && !replaced.contains(found.getId()));
		Set<ModCandidateImpl> old = Collections.newSetFromMap(new IdentityHashMap<>());
		for (ModContainer mod : running.values()) {
			if (!again) checkNotRunning(mod, all);
			if (replaced.contains(mod.getMetadata().getId())) gone.add((ModContainerImpl) mod);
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
		Set<String> leaving = new HashSet<>(replaced);
		gone.forEach(mod -> leaving.addAll(mod.getMetadata().getProvides()));
		for (ModCandidateImpl mod : added) {
			if (isStaying(mod.getId(), leaving)) throw new NotLiveException("It brings another version of " + mod.getMetadata().getName() + ", which needs a restart");
			for (String name : mod.getProvides()) {
				if (isStaying(name, leaving)) throw new NotLiveException(mod.getMetadata().getName() + " replaces " + name + ", which needs a restart");
			}
		}
		return added;
	}

	/** Nothing gets replaced without asking for it. */
	private static void checkNotRunning(ModContainer mod, List<ModCandidateImpl> found) throws NotLiveException {
		for (ModCandidateImpl one : found) {
			if (!one.isRoot() || !one.getId().equals(mod.getMetadata().getId())) continue;
			String running = mod.getMetadata().getName() + " " + mod.getMetadata().getVersion() + " is running already";
			if (one.getVersion().equals(mod.getMetadata().getVersion())) throw NotLiveException.never(running, null);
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

	private List<ModCandidateImpl> discover(Collection<Path> jars, Map<String, Set<ModCandidateImpl>> otherSide, Map<String, ModContainer> running, Set<String> replaced)
			throws IOException, NotLiveException, ReflectiveOperationException {
		Map<Path, Path> originals = new LinkedHashMap<>();
		for (Path jar : jars) originals.put(copy(jar, running, replaced), jar.toAbsolutePath().normalize());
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

	/**
	 * The same content always gets the same path, so a second try finds the classes of the first one. Only the copy of a
	 * mod that runs is another one each time.
	 */
	private Path copy(Path jar, Map<String, ModContainer> running, Set<String> replaced) throws IOException {
		byte[] content = Files.readAllBytes(jar);
		ModContainer old = running.get(id(content));
		String name = jar.getFileName().toString();
		String file = name.endsWith(".jar") && !name.startsWith(".") ? name : "mod.jar";
		int number = old == null ? 0 : NUMBER.incrementAndGet();
		Path folder = Files.createDirectories(copies.resolve(old == null ? hash(content) : hash(content) + RENAMED + number));
		try (Stream<Path> known = Files.list(folder)) {
			Path earlier = known.filter(each -> each.toString().endsWith(".jar")).findFirst().orElse(null);
			if (earlier != null) return LoaderUtil.normalizeExistingPath(earlier);
		}
		Path part = Files.write(folder.resolve("part"), content);
		if (old != null) {
			replaced.add(old.getMetadata().getId());
			Path renamed = folder.resolve("renamed");
			Renamer.rename(part, renamed, number, inner -> isOwnAndChanged(inner, old, running, replaced));
			Files.delete(part);
			part = renamed;
		}
		return LoaderUtil.normalizeExistingPath(Files.move(part, folder.resolve(file), StandardCopyOption.ATOMIC_MOVE));
	}

	/** Whether a jar inside is another one than what runs, and only the replaced mod has it. Then it gets replaced too. */
	private static boolean isOwnAndChanged(byte[] jar, ModContainer outer, Map<String, ModContainer> running, Set<String> replaced) {
		try {
			ModContainer inner = running.get(id(jar));
			if (inner == null || !isInside(inner, outer)) return false;
			for (Path file : ((ModContainerImpl) inner).getCodeSourcePaths()) {
				if (Arrays.equals(Files.readAllBytes(file), jar)) return false;
			}
			replaced.add(inner.getMetadata().getId());
			return true;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static boolean isInside(ModContainer inner, ModContainer outer) {
		for (Optional<ModContainer> each = inner.getContainingMod(); each.isPresent(); each = each.get().getContainingMod()) {
			if (each.get().getMetadata().getId().equals(outer.getMetadata().getId())) return true;
		}
		return false;
	}

	/** @return empty if this is no mod, the loader says then what is wrong */
	private static String id(byte[] jar) throws IOException {
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar))) {
			for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				if (!entry.getName().equals("fabric.mod.json")) continue;
				JsonElement id = JsonParser.parseString(new String(zip.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject().get("id");
				return id == null ? "" : id.getAsString();
			}
		} catch (JsonParseException | IllegalStateException | UnsupportedOperationException e) {
			return "";
		}
		return "";
	}

	private static String hash(byte[] content) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content), 0, 16);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e); // every Java has it
		}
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
			if (about.getEntrypoints("preLaunch").stream().anyMatch(entry -> LOADERS.contains(entry.getValue()))) throw new NotLiveException(about.getName() + " has to run before the game starts");
			if (about.containsCustomValue(COMPONENTS) && FabricLoader.getInstance().isModLoaded(COMPONENTS + "-base")) throw new NotLiveException(about.getName() + " adds components, which only works from the start");
			if (!about.getOldInitializers().isEmpty()) throw new NotLiveException(about.getName() + " is made for a very old Fabric Loader");
			for (String key : about.getEntrypointKeys()) {
				for (var entry : about.getEntrypoints(key)) {
					if (!languages.contains(entry.getAdapter())) throw new NotLiveException(about.getName() + " needs the language " + entry.getAdapter());
				}
			}
		}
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
		List<Path> jars = addToClassPath(fresh.mods());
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

	private static List<Path> addToClassPath(List<ModContainerImpl> mods) throws NotLiveException {
		for (ModContainerImpl mod : mods) {
			Path earlier = ON_CLASS_PATH.get(mod.getMetadata().getId());
			boolean isRenamed = mod.getCodeSourcePaths().stream().allMatch(jar -> String.valueOf(jar.getParent().getFileName()).contains(RENAMED));
			if (earlier != null && !isRenamed && !mod.getCodeSourcePaths().contains(earlier)) throw new NotLiveException("Another version of " + mod.getMetadata().getName() + " was tried before, this one needs a restart");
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
		for (ModContainerImpl mod : fresh.mods()) {
			String id = mod.getMetadata().getId();
			AlwaysOn.MODS.joins(id);
			mod.getCodeSourcePaths().forEach(jar -> ModOwners.add(jar, mod.getMetadata()));
			if (!AlwaysOn.MODS.test(id)) Gates.set(id, false);
		}
		Runnable forget = () -> { };
		boolean isIn = false;
		try {
			forget = LoaderAccess.register(fresh.mods(), fresh.gone());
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
				fresh.ids().forEach(AlwaysOn.MODS::leaves);
			}
		}
	}
}
