package dev.qdhshamiro.livemods.engine.boost;

import java.io.IOException;
import java.lang.instrument.UnmodifiableClassException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.mixin.FabricUtil;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.service.MixinService;

import net.fabricmc.loader.impl.launch.FabricLauncherBase;

import dev.qdhshamiro.livemods.engine.gate.Hook;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;
import dev.qdhshamiro.livemods.engine.gate.Taken;

/** Adds the mixins of new mods while the game runs, all of them or none. */
public final class LateMods {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	/** Classes that were loaded while a mod tried to join and could not. Its mixins are still in there, switched off. */
	private static final Set<String> LEFT_OVER = new HashSet<>();
	private static final int TRIES = 10;

	private final LateMixins mixins = LateMixins.get();
	private final List<MixinFile> mixinFiles;
	private final NewFiles files;
	private final LateTweaks tweaks;
	/** Internal names of the classes that the mods change. */
	private final Set<String> targets;
	/** Those that lose the mixins of a mod for good. */
	private final Set<String> left;
	private final List<LateTweaks.Replacement> replacements;
	private final Map<String, Class<?>> loaded = new HashMap<>();
	private final Map<Class<?>, byte[]> code = new HashMap<>();

	private final World before = World.current();
	private final World world = before.copy();
	private final List<Reshaper> all = new ArrayList<>();

	private LateMods(List<MixinFile> mixinFiles, NewFiles files, LateTweaks tweaks, Set<String> leaving) throws NotLiveException, IOException {
		this.mixinFiles = new ArrayList<>(mixinFiles); // a plugin may name more
		for (MixinFile file : mixinFiles) Taken.joins(file.modId());
		this.files = files;
		this.tweaks = tweaks;
		targets = files.targets(mixinFiles);
		left = mixins.targetsOf(leaving);
		targets.addAll(left);
		replacements = tweaks.replacements(new Members(), files.classes());
		for (LateTweaks.Replacement each : replacements) targets.add(each.parent());
	}

	/**
	 * Has to run between two ticks.
	 *
	 * @param jars   the files of the mods. They must be on the class path already, but none of their classes may be loaded,
	 *               and {@link dev.qdhshamiro.livemods.engine.boot.AlwaysOn} has to know that the mods join
	 * @param tweaks what they open up, only good for one try
	 * @throws NotLiveException if they need a restart. Then nothing has changed
	 */
	public static void join(List<MixinFile> mixinFiles, Collection<Path> jars, LateTweaks tweaks) throws NotLiveException {
		join(mixinFiles, jars, tweaks, Set.of());
	}

	/** @param leaving retired mixin files of mods without a switch, which go out of the classes in the same moment */
	public static void join(List<MixinFile> mixinFiles, Collection<Path> jars, LateTweaks tweaks, Set<String> leaving) throws NotLiveException {
		try (NewFiles files = new NewFiles(jars)) {
			tweaks.use(new Members());
			new LateMods(mixinFiles, files, tweaks, leaving).run();
		} catch (IOException e) {
			throw new NotLiveException("Its files cannot be read", e);
		} catch (NotLiveException e) {
			// the player only gets to read the reason
			if (e.getCause() != null) LOG.info("New mods need a restart. {}", e.getMessage(), e.getCause());
			for (Throwable each : e.getSuppressed()) LOG.info("The whole class new does not work either: {}", each.getMessage(), each.getCause());
			throw e;
		}
	}

	private void run() throws NotLiveException {
		try {
			for (int tries = 0; tries < TRIES; tries++) {
				look();
				if (join()) return;
			}
			throw new NotLiveException("The game is still loading what it changes, please try again");
		} finally {
			synchronized (mixins.lock()) {
				if (mixins.isPaused()) mixins.remove(mixinFiles);
			}
		}
	}

	/**
	 * Another copy of a mod is coming, the mixins of this one stay out of every class from now on.
	 *
	 * @param configs the mixin files of the old copy
	 * @param gone    what the old copy is called now
	 * @return takes it back
	 */
	public static Runnable retire(Set<String> configs, String gone) throws NotLiveException {
		return LateMixins.get().retire(configs, gone);
	}

	/**
	 * Mixins that the mod has only given to Mixin just now, while it starts.
	 *
	 * @param compatibility the Mixin version it was made for
	 * @param jars          like for {@link #join}
	 * @throws NotLiveException if they need a restart. Then they are not used
	 */
	public static void joinStrays(String modId, int compatibility, Collection<Path> jars) throws NotLiveException {
		List<MixinFile> files = LateMixins.get().strays().stream().map(name -> new MixinFile(name, modId, compatibility)).toList();
		if (!files.isEmpty()) join(files, jars, new LateTweaks());
	}

	/** Reads the classes that are loaded already. Java may load others for that, so Mixin must not be locked yet. */
	private void look() throws NotLiveException {
		mixins.passed().clear();
		for (String target : targets) {
			// this waits for other threads that are loading the class right now
			if (!FabricLauncherBase.getLauncher().isClassLoaded(target.replace('/', '.')) || Boost.isOn()) continue;
			throw new NotLiveException("It changes " + CodeChanger.shortName(target) + ", which needs Boost or a restart");
		}
		if (!Boost.isOn()) return;
		try {
			files.await();
		} catch (IOException e) {
			throw new NotLiveException("Its files cannot be read", e);
		}
		loaded.putAll(Boost.loaded(targets));
		Set<Class<?>> unknown = new HashSet<>();
		loaded.forEach((name, type) -> {
			if (!code.containsKey(type) && before.shape(name) == null) unknown.add(type);
		});
		if (unknown.isEmpty()) return;
		try {
			code.putAll(Boost.codeOf(unknown));
		} catch (UnmodifiableClassException | LinkageError e) {
			throw new NotLiveException("Java does not show the code of the game", e);
		}
	}

	/**
	 * Mixin is locked while the new code is made, so that no class of the game gets only half of it. But no class may be
	 * loaded under that lock: another thread that is loading the same one waits for Mixin and would never finish.
	 *
	 * @return false if another thread has loaded one of the classes since the last look. Then nothing has changed
	 */
	private boolean join() throws NotLiveException {
		Map<String, List<Hook>> hooks;
		synchronized (mixins.lock()) {
			List<IMixinConfig> configs = mixins.add(mixinFiles);
			boolean isNew = false;
			for (IMixinConfig config : configs) {
				for (String target : config.getTargets()) isNew |= targets.add(target.replace('.', '/'));
			}
			if (isNew || !Collections.disjoint(mixins.passed(), targets)) {
				mixins.pause(mixinFiles);
				return false;
			}
			Set<String> passed = Set.copyOf(mixins.passed());
			mixins.passed().clear();
			hooks = HookRegistry.all();
			try {
				merge(configs);
				if (needsParents() || needsUsers(passed)) {
					reset(hooks);
					all.clear();
					return false;
				}
				checkStuck(configs);
				write();
			} catch (Throwable e) {
				throw undo(hooks, e);
			}
		}
		try {
			switchTo();
			return true;
		} catch (Throwable e) {
			Finals.undo();
			throw undo(hooks, e);
		}
	}

	private NotLiveException undo(Map<String, List<Hook>> hooks, Throwable problem) {
		reset(hooks);
		return problem instanceof NotLiveException reason ? reason : new NotLiveException("Java does not take its code while the game runs", problem);
	}

	private void reset(Map<String, List<Hook>> hooks) {
		before.use();
		synchronized (mixins.lock()) {
			HookRegistry.reset(hooks, all.stream().map(each -> each.shape.type.getName()).collect(Collectors.toSet()));
			mixins.pause(mixinFiles);
			mixins.passed().stream().filter(targets::contains).forEach(LEFT_OVER::add);
		}
	}

	/**
	 * A class that gets its own version of an inherited method needs help from the parent that has it.
	 *
	 * @return whether the code of such a parent is still unknown. Then everything has to start again with it
	 */
	private boolean needsParents() throws NotLiveException {
		Map<String, Reshaper> known = new HashMap<>();
		for (Reshaper each : all) known.put(each.shape.loaded.name, each);
		boolean isNew = false;
		for (Reshaper each : all) {
			for (var override : each.shape.overrides.entrySet()) {
				String parent = override.getValue();
				if (known.containsKey(parent)) {
					int split = override.getKey().indexOf('(');
					known.get(parent).shape.forward(override.getKey().substring(0, split), override.getKey().substring(split));
				} else if (targets.add(parent)) {
					isNew = true;
				} else if (!isNew) {
					throw new NotLiveException("It changes what " + CodeChanger.shortName(each.shape.loaded.name) + " gets from " + CodeChanger.shortName(parent) + ", which Java only allows at the start");
				}
			}
		}
		if (isNew) return true;
		for (Reshaper each : all) each.checkOverrides(known.keySet());
		return false;
	}

	/** @return the classes that change and the interfaces they get */
	private Set<String> changed() {
		Set<String> types = new HashSet<>();
		for (Reshaper each : all) {
			types.add(each.shape.loaded.name);
			types.addAll(each.shape.interfaces);
		}
		return types;
	}

	/**
	 * Code that was loaded before does not look for an interface that some class only gets now. It has to be changed.
	 *
	 * @param passed classes that other threads have loaded since the last look, or are just loading
	 * @return whether there is more of such code. Then everything has to start again with it
	 */
	private boolean needsUsers(Set<String> passed) throws NotLiveException, IOException {
		// a mixin plugin may have loaded some of the mod before the mod could tell it what is new
		if (Boost.isOn() && targets.addAll(files.early(changed(), passed))) return true;
		Set<String> ducks = new HashSet<>();
		for (Reshaper each : all) {
			for (String type : each.shape.interfaces) {
				if (!before.isDuck(type) && !files.has(type) && !type.equals(Copies.CLONEABLE)) ducks.add(type);
			}
		}
		if (ducks.isEmpty()) return false;
		if (!Boost.isOn()) {
			for (String type : ducks) {
				if (FabricLauncherBase.getLauncher().isClassLoaded(type.replace('/', '.'))) throw new NotLiveException("It changes what counts as " + CodeChanger.shortName(type) + ", which needs Boost or a restart");
			}
			return false;
		}
		return targets.addAll(Boost.mentioning(ducks));
	}

	/** Puts the new mixins into the classes that were loaded too early. */
	private void merge(List<IMixinConfig> configs) throws NotLiveException {
		Members members = new Members();
		for (Map.Entry<String, Class<?>> each : loaded.entrySet()) {
			String name = each.getKey();
			if (LEFT_OVER.contains(name)) throw new NotLiveException(CodeChanger.shortName(name) + " still has something from a mod that could not join, which needs a restart");
			Shape shape = before.shape(name);
			if (shape == null && !code.containsKey(each.getValue())) throw new NotLiveException("Java does not show the code of " + CodeChanger.shortName(name));
			shape = shape == null ? new Shape(each.getValue(), code.get(each.getValue())) : shape.next();
			for (LateTweaks.Replacement one : replacements) {
				if (one.parent().equals(name)) shape.replaced(one.name(), one.desc(), one.by());
			}
			Reshaper reshaper = new Reshaper(shape, members, mixins.mixinsFor(configs, name.replace('/', '.')), files::has);
			all.add(reshaper);
			reshaper.merge(mixins, left.contains(name));
		}
	}

	/** @return hooks of this mod that only work from the next start of the game on */
	public static List<String> skipped(String mod) {
		return MissedStart.skipped(mod);
	}

	/**
	 * A mod can change how the game makes what it keeps in a static field. Others may have the old object under a name.
	 *
	 * @param listener gets the old object and the one that counts from now on. If the mod cannot join after all, it hears of
	 *                 the way back, too
	 */
	public static void whenReplaced(BiConsumer<Object, Object> listener) {
		Finals.whenReplaced(listener);
	}

	/** What such a mod takes away is still in use by objects that are there already. */
	private void checkStuck(List<IMixinConfig> configs) throws NotLiveException {
		for (IMixinConfig config : configs) {
			if (HookRegistry.isStuck(FabricUtil.getModId(config))) throw new NotLiveException("It takes something away from the game, which only works from the start");
		}
	}

	private void write() throws NotLiveException, IOException {
		for (Reshaper each : all) world.put(each.shape);
		tweaks.addTo(world);
		for (Reshaper each : all) each.write(world);
		files.check(world, tweaks);
		world.announce();
	}

	private void switchTo() throws Throwable {
		for (Reshaper each : all) each.define();
		world.use();
		Finals.hold();
		for (Reshaper each : all) each.extend();
		for (Reshaper each : all) each.start();
		List<LateObjects.Missed> missed = new ArrayList<>();
		List<MissedOpening.Hook> opening = new ArrayList<>();
		List<MissedMain.Hook> first = new ArrayList<>();
		List<MissedBoot.Hook> boot = new ArrayList<>();
		for (Reshaper each : all) {
			first.addAll(each.first());
			missed.addAll(each.missed());
			opening.addAll(each.opening());
			boot.addAll(each.boot());
		}
		if (!all.isEmpty()) Boost.replace(Reshaper.results(all));
		Finals.release();
		for (Reshaper each : all) each.finish();
		LateObjects.add(missed);
		MissedOpening.add(opening);
		MissedMain.add(first);
		MissedBoot.add(boot);
	}
}
