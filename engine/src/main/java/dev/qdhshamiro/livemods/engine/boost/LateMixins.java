package dev.qdhshamiro.livemods.engine.boost;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.mixin.FabricUtil;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.ClassInfo;
import org.spongepowered.asm.mixin.transformer.Config;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.ext.Extensions;
import org.spongepowered.asm.mixin.transformer.ext.IClassGenerator;
import org.spongepowered.asm.mixin.transformer.ext.IExtension;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;
import org.spongepowered.asm.service.IClassTracker;
import org.spongepowered.asm.service.IMixinService;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.util.ReEntranceLock;

import dev.qdhshamiro.livemods.engine.boot.LiveEngine;
import dev.qdhshamiro.livemods.engine.boot.OpenGame;
import dev.qdhshamiro.livemods.engine.boot.Relay;

/** Lets Mixin take more mixins after the game has started. Mixin has no public way for that. */
final class LateMixins implements IExtension {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final String PACKAGE = "org.spongepowered.asm.mixin.transformer.";
	private static LateMixins instance;

	private final MixinEnvironment environment = MixinEnvironment.getDefaultEnvironment();
	private final Object transformer;
	private final Object processor;
	private final Extensions extensions;
	private final Object session;
	private final ReEntranceLock busy;
	private final Collection<?> configs;
	private final Method select;
	private final Method mixinsFor;
	private final Constructor<?> newContext;
	private final Method applyMixins;
	private final Method suppressed;
	private final Method mapper;
	private final Field nextMethod;
	private final Field nextField;
	/** Where Mixin keeps its service, and each file the one it was made with. */
	private final Object services;
	private final Field service;
	private final Field serviceOfConfig;
	private final Field environmentOfConfig;
	private final IMixinService blind;
	private volatile boolean isBlind;
	private final Collection<?> pending;
	private final Set<?> registered;
	private final Map<?, ?> known;
	private final Set<?> allMixins;
	private final Field preparedMixins;
	private final Field pendingMixins;
	private final Method targets;
	private final Field mixinsOfClass;
	private final Field fieldsOfClass;
	/** The copies of inner classes that Mixin has made or will make, by name. */
	private final Map<?, ?> copies;
	private final Field decorations;
	/** Configs of copies that have been replaced, and what is in them. Their mixins go nowhere any more. */
	private final List<Object> retired = new ArrayList<>();
	private final Set<String> retiredMixins = new HashSet<>();
	/** What Mixin has not used at the start and never will. */
	private final Set<Config> unused = Set.copyOf(Mixins.getConfigs());
	/** Configs of mods that are still joining. No class gets their mixins for now. */
	private final List<IMixinConfig> paused = new ArrayList<>();
	private int round;
	private boolean applying;
	/** Classes that other code has loaded, or is just loading. */
	private final Set<String> passed = ConcurrentHashMap.newKeySet();

	private LateMixins() throws ReflectiveOperationException {
		transformer = environment.getActiveTransformer();
		processor = field(transformer.getClass(), "processor").get(transformer);
		extensions = (Extensions) ((IMixinTransformer) transformer).getExtensions();
		session = field(processor.getClass(), "sessionId").get(processor);
		configs = (Collection<?>) field(processor.getClass(), "configs").get(processor);
		busy = (ReEntranceLock) field(processor.getClass(), "lock").get(processor);
		select = open(processor.getClass().getDeclaredMethod("select", MixinEnvironment.class));
		pending = (Collection<?>) field(processor.getClass(), "pendingConfigs").get(processor);
		Class<?> config = Class.forName(PACKAGE + "MixinConfig");
		mixinsFor = open(config.getDeclaredMethod("getMixinsFor", String.class));
		preparedMixins = field(config, "mixins");
		pendingMixins = field(config, "pendingMixins");
		decorations = field(config, "decorations");
		allMixins = (Set<?>) field(config, "globalMixinList").get(null);
		registered = (Set<?>) field(Mixins.class, "registeredConfigs").get(null);
		known = (Map<?, ?>) field(Config.class, "allConfigs").get(null);
		targets = open(Class.forName(PACKAGE + "MixinInfo").getDeclaredMethod("getTargets"));
		mixinsOfClass = field(ClassInfo.class, "mixins");
		fieldsOfClass = field(ClassInfo.class, "fields");
		Class<?> context = Class.forName(PACKAGE + "TargetClassContext");
		newContext = context.getDeclaredConstructor(MixinEnvironment.class, Extensions.class, String.class, String.class, ClassNode.class, SortedSet.class);
		newContext.setAccessible(true);
		applyMixins = open(context.getDeclaredMethod("applyMixins"));
		suppressed = open(context.getDeclaredMethod("getSuppressedExceptions"));
		mapper = open(ClassInfo.class.getDeclaredMethod("getMethodMapper"));
		nextMethod = field(mapper.getReturnType(), "nextUniqueMethodIndex");
		nextField = field(mapper.getReturnType(), "nextUniqueFieldIndex");
		services = field(MixinService.class, "instance").get(null);
		service = field(MixinService.class, "service");
		serviceOfConfig = field(config, "service");
		environmentOfConfig = field(config, "env");
		blind = blind((IMixinService) service.get(services));
		Object generator = extensions.getGenerator(Class.forName(PACKAGE + "InnerClassGenerator").asSubclass(IClassGenerator.class));
		copies = (Map<?, ?>) field(generator.getClass(), "innerClasses").get(generator);
		extensions.add(this);
		watch();
	}

	/** The loader gives every class to Mixin through here. */
	private void watch() throws ReflectiveOperationException {
		Object loader = OpenGame.loader();
		Field field = OpenGame.transformer(loader);
		Object current = field.get(loader);
		field.set(loader, new Relay(current, (name, work) -> {
			synchronized (transformer) {
				Object result = work.get();
				if (name != null) passed.add(name.replace('.', '/'));
				return result;
			}
		}));
	}

	private static Object call(Object real, Method method, Object[] arguments) throws Throwable {
		try {
			return method.invoke(real, arguments);
		} catch (InvocationTargetException e) {
			throw e.getCause();
		}
	}

	static synchronized LateMixins get() throws NotLiveException {
		if (instance == null) {
			try {
				loadEngine();
				instance = new LateMixins();
			} catch (ReflectiveOperationException | IOException | URISyntaxException | RuntimeException e) {
				throw new NotLiveException("This version of Fabric Loader cannot take mods while the game runs", e);
			}
		}
		return instance;
	}

	/** Every thread that loads a class of the game may need these. Nobody may load them for the first time while Mixin is locked. */
	private static void loadEngine() throws IOException, URISyntaxException, ClassNotFoundException {
		String engine = LiveEngine.class.getPackageName().replace(".boot", "");
		Path file = Path.of(LateMixins.class.getProtectionDomain().getCodeSource().getLocation().toURI());
		try (NewFiles own = new NewFiles(List.of(file))) {
			for (String part : List.of("boost", "gate", "owner", "util")) {
				for (String type : own.classesIn((engine + '.' + part).replace('.', '/'))) Class.forName(type.replace('/', '.'), false, LateMixins.class.getClassLoader());
			}
		}
	}

	private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
		Field field = owner.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	private static Method open(Method method) {
		method.setAccessible(true);
		return method;
	}

	/** While this is locked, no class of the game goes through Mixin. Loading a class goes through it, too. */
	Object lock() {
		return transformer;
	}

	/**
	 * Some mods tell Mixin about their files on their own. After the start Mixin takes them for a mistake, and then no class
	 * loads any more. So they are taken out before Mixin sees them.
	 *
	 * @return their names
	 */
	List<String> strays() {
		List<String> names = Mixins.getConfigs().stream().filter(config -> !unused.contains(config)).map(Config::getName).toList();
		forget(names);
		return names;
	}

	/**
	 * Reads the configs, if they are not only paused. From now on their mixins go into every class that gets loaded.
	 *
	 * @param files gets those that a plugin of one of them hands to Mixin while it is read
	 */
	List<IMixinConfig> add(List<MixinFile> files) throws NotLiveException {
		List<String> strays = strays();
		if (!strays.isEmpty()) LOG.warn("Nobody uses {}, they came after the start of the game", strays);
		if (isPaused()) return goOn();
		Set<String> names = new HashSet<>();
		for (MixinFile file : files) {
			if (registered.contains(file.name()) || !names.add(file.name())) throw new NotLiveException("Its file " + file.name() + " was already used since the game started");
		}
		List<IMixinConfig> added = new ArrayList<>();
		try {
			for (MixinFile file : files) {
				Mixins.addConfiguration(file.name());
				IMixinConfig config = Mixins.getConfigs().stream().filter(each -> each.getName().equals(file.name())).findFirst().map(Config::getConfig)
						.orElseThrow(() -> new NotLiveException("Its file " + file.name() + " cannot be read"));
				decorate(config, file);
				added.add(config);
			}
			prepare();
			addFromPlugins(files, added);
			if (!configs.containsAll(added)) throw new NotLiveException("Its mixins do not fit this version of the game");
			for (IMixinConfig config : added) adoptCopies(config);
			return added;
		} catch (RuntimeException | Error e) { // Mixin has errors of its own
			remove(files);
			throw new NotLiveException("Its mixins cannot be read", e);
		} catch (NotLiveException e) {
			remove(files);
			throw e;
		}
	}

	private static void decorate(IMixinConfig config, MixinFile file) {
		config.decorate(FabricUtil.KEY_MOD_ID, file.modId());
		config.decorate(FabricUtil.KEY_COMPATIBILITY, file.compatibility());
	}

	/**
	 * A plugin may give Mixin more files while Mixin asks it about its own. Mixin would read them at the next class that
	 * loads, too late for those that are loaded. They count as files of the first mod.
	 */
	private void addFromPlugins(List<MixinFile> files, List<IMixinConfig> added) throws NotLiveException {
		if (files.isEmpty()) return;
		MixinFile first = files.get(0);
		for (boolean isMore = true; isMore;) {
			Set<String> names = names(files);
			List<Config> more = Mixins.getConfigs().stream().filter(config -> !unused.contains(config) && !names.contains(config.getName())).toList();
			for (Config config : more) {
				decorate(config.getConfig(), first);
				added.add(config.getConfig());
				files.add(new MixinFile(config.getName(), first.modId(), first.compatibility()));
			}
			isMore = !more.isEmpty();
			if (isMore) prepare();
		}
	}

	/** The service of Mixin, but no class is loaded while new mixins are read. */
	private IMixinService blind(IMixinService real) {
		IClassTracker tracker = real.getClassTracker();
		Object unaware = Proxy.newProxyInstance(IClassTracker.class.getClassLoader(), new Class<?>[] {IClassTracker.class},
				(proxy, method, arguments) -> isBlind && method.getName().equals("isClassLoaded") ? false : call(tracker, method, arguments));
		return (IMixinService) Proxy.newProxyInstance(IMixinService.class.getClassLoader(), new Class<?>[] {IMixinService.class},
				(proxy, method, arguments) -> method.getName().equals("getClassTracker") ? unaware : call(real, method, arguments));
	}

	/** Mixin refuses mixins for classes that are loaded. Those are what {@link Reshaper} is for, so nobody tells Mixin. */
	private void prepare() throws NotLiveException {
		try {
			Object real = service.get(services);
			for (Config config : Mixins.getConfigs()) {
				if (unused.contains(config)) continue;
				serviceOfConfig.set(config.getConfig(), blind);
				// some want to be there before the others, but that part of the start is over
				environmentOfConfig.set(config.getConfig(), environment);
			}
			// files that a plugin adds now get it from here
			service.set(services, blind);
			isBlind = true;
			busy.push(); // some mods have a class that decides about their mixins, and loading it must not start all of this again
			try {
				select.invoke(processor, environment);
			} finally {
				busy.pop();
				isBlind = false;
				service.set(services, real);
			}
		} catch (InvocationTargetException e) {
			throw new NotLiveException("Its mixins do not fit this version of the game", e.getCause());
		} catch (IllegalAccessException e) {
			throw new NotLiveException("Mixin does not take new mixins", e);
		}
	}

	/**
	 * Mixin makes its copy of an inner class only once and remembers the mixin that asked first. If that one was forgotten
	 * and the file came again, the new mixin would not find the copy and its code would keep the old name.
	 */
	private void adoptCopies(IMixinConfig config) throws NotLiveException {
		try {
			Map<String, Object> mixins = new HashMap<>();
			for (Field list : List.of(preparedMixins, pendingMixins)) {
				for (Object mixin : (List<?>) list.get(config)) mixins.put(((IMixinInfo) mixin).getClassRef(), mixin);
			}
			for (Object copy : copies.values()) {
				Field mixin = field(copy.getClass(), "mixin");
				Object now = mixins.get(((IMixinInfo) mixin.get(copy)).getClassRef());
				if (now == null) continue;
				mixin.set(copy, now);
				field(copy.getClass(), "owner").set(copy, now);
			}
		} catch (ReflectiveOperationException e) {
			throw new NotLiveException("Mixin does not take new mixins", e);
		}
	}

	/**
	 * Their mixins stay out of every class from now on. What they have done to loaded classes is only known by
	 * {@code gone}, the name their mod has now.
	 *
	 * @return takes it back
	 */
	@SuppressWarnings("unchecked")
	Runnable retire(Set<String> names, String gone) {
		synchronized (lock()) {
			Collection<Object> all = (Collection<Object>) configs;
			List<Object> found = all.stream().filter(config -> names.contains(((IMixinConfig) config).getName())).toList();
			Set<String> mixins = new HashSet<>();
			Map<Object, Object> before = new HashMap<>();
			try {
				for (Object config : found) {
					before.put(config, ((Map<String, Object>) decorations.get(config)).put(FabricUtil.KEY_MOD_ID, gone));
					for (Field list : List.of(preparedMixins, pendingMixins)) {
						for (Object mixin : (List<?>) list.get(config)) mixins.add(((IMixinInfo) mixin).getClassName());
					}
				}
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
			all.removeAll(found);
			retired.addAll(found);
			retiredMixins.addAll(mixins);
			return () -> {
				synchronized (lock()) {
					for (Object config : found) {
						try {
							((Map<String, Object>) decorations.get(config)).put(FabricUtil.KEY_MOD_ID, before.get(config));
						} catch (IllegalAccessException e) {
							throw new IllegalStateException(e);
						}
					}
					retired.removeAll(found);
					retiredMixins.removeAll(mixins);
					all.addAll(found);
					if (all instanceof List<?> list) Collections.sort((List<IMixinConfig>) (List<?>) list, Comparator.comparingInt(IMixinConfig::getPriority));
				}
			};
		}
	}

	/** @return internal names of the classes that these retired files change */
	Set<String> targetsOf(Set<String> names) {
		Set<String> found = new HashSet<>();
		for (Object each : retired) {
			if (!names.contains(((IMixinConfig) each).getName())) continue;
			for (String target : ((IMixinConfig) each).getTargets()) found.add(target.replace('.', '/'));
		}
		return found;
	}

	/** Whether this mixin belongs to a copy that has been replaced. */
	boolean isRetired(String mixin) {
		return retiredMixins.contains(mixin);
	}

	/** @return whether something of a replaced copy is in the class */
	boolean hasRetired(ClassNode node) {
		return Stream.concat(node.methods.stream().map(method -> method.visibleAnnotations), node.fields.stream().map(field -> field.visibleAnnotations))
				.anyMatch(annotations -> isRetired(Rebuild.mixinOf(annotations)));
	}

	/** Takes out what replaced copies have added, so that the same mixins of a new copy find the class free. */
	void removeRetired(ClassNode node) {
		node.methods.removeIf(method -> isRetired(Rebuild.mixinOf(method.visibleAnnotations)));
		node.fields.removeIf(field -> isRetired(Rebuild.mixinOf(field.visibleAnnotations)));
	}

	/** @return the replaced mixins that were in this class when it was loaded, as {@code loaded} shows it */
	SortedSet<IMixinInfo> retiredIn(String target, ClassNode loaded) throws NotLiveException {
		Set<String> there = Stream.concat(loaded.methods.stream().map(method -> method.visibleAnnotations), loaded.fields.stream().map(field -> field.visibleAnnotations))
				.map(Rebuild::mixinOf).filter(this::isRetired).collect(Collectors.toSet());
		SortedSet<IMixinInfo> mixins = mixinsFor(retired, target);
		mixins.removeIf(mixin -> !there.contains(mixin.getClassName()));
		return mixins;
	}

	/**
	 * No class gets these mixins until they are added again. Nobody reads them again then: the class with which some mods
	 * decide about their mixins does not start twice.
	 */
	void pause(List<MixinFile> files) {
		Set<String> names = names(files);
		for (Object each : List.copyOf(configs)) {
			if (each instanceof IMixinConfig config && names.contains(config.getName()) && configs.remove(config)) paused.add(config);
		}
	}

	boolean isPaused() {
		return !paused.isEmpty();
	}

	@SuppressWarnings("unchecked") // Mixin does not show the class of its configs
	private List<IMixinConfig> goOn() {
		List<IMixinConfig> again = List.copyOf(paused);
		((Collection<IMixinConfig>) configs).addAll(again);
		paused.clear();
		return again;
	}

	private static Set<String> names(List<MixinFile> files) {
		return files.stream().map(MixinFile::name).collect(Collectors.toSet());
	}

	/** Mixin forgets the files, so that they can join later. */
	void remove(List<MixinFile> files) {
		forget(names(files));
	}

	private void forget(Collection<String> names) {
		registered.removeAll(names);
		known.keySet().removeAll(names);
		Mixins.getConfigs().removeIf(config -> names.contains(config.getName()));
		for (Collection<?> some : List.of(pending, configs, paused)) {
			for (Object config : List.copyOf(some)) {
				if (!names.contains(((IMixinConfig) config).getName())) continue;
				some.remove(config);
				forget(config);
			}
		}
	}

	private void forget(Object config) {
		try {
			for (Field list : List.of(preparedMixins, pendingMixins)) {
				for (Object mixin : (List<?>) list.get(config)) {
					allMixins.remove(((IMixinInfo) mixin).getClassName());
					for (Object target : (List<?>) targets.invoke(mixin)) ((Set<?>) mixinsOfClass.get(target)).remove(mixin);
				}
			}
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** @return the mixins of all mods for this class */
	SortedSet<IMixinInfo> mixinsFor(String target) throws NotLiveException {
		return mixinsFor(configs, target);
	}

	/** Leaves out what would only have mattered at the start of the class. */
	SortedSet<IMixinInfo> mixinsFor(Collection<?> from, String target) throws NotLiveException {
		SortedSet<IMixinInfo> mixins = new TreeSet<>();
		try {
			for (Object each : from) {
				IMixinConfig config = (IMixinConfig) each;
				if (!config.getTargets().contains(target)) continue;
				for (Object mixin : (List<?>) mixinsFor.invoke(config, target)) mixins.add((IMixinInfo) mixin);
			}
		} catch (ReflectiveOperationException e) {
			throw new NotLiveException("Mixin does not tell its mixins", e);
		}
		mixins.removeIf(mixin -> LateStart.isOver(mixin.getClassName()));
		return mixins;
	}

	/** Does to the class what Mixin does while a class is loaded. */
	void apply(ClassNode node, SortedSet<IMixinInfo> mixins) throws NotLiveException {
		applying = true;
		round++;
		Map<MethodNode, Integer> closed = closeAgain(node);
		try {
			for (IMixinInfo mixin : mixins) forgetNames(mixin);
			Object context = newContext.newInstance(environment, extensions, session, node.name.replace('/', '.'), node, mixins);
			applyMixins.invoke(context);
			for (Object problem : (List<?>) suppressed.invoke(context)) throw new NotLiveException(misfit(node), (Throwable) problem);
		} catch (InvocationTargetException e) {
			throw new NotLiveException(misfit(node), e.getCause());
		} catch (ReflectiveOperationException e) {
			throw new NotLiveException("Mixin does not apply mixins now", e);
		} finally {
			closed.forEach((method, open) -> method.access = method.access & ~Opcodes.ACC_PRIVATE | open);
			MethodNode start = Members.method(node, MissedStart.METHOD, "()V");
			if (start != null) recount(start);
			applying = false;
		}
	}

	/** When Mixin adds a value to an enum, the list of instructions loses count of them. */
	private static void recount(MethodNode method) {
		List<AbstractInsnNode> code = new ArrayList<>();
		for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) code.add(insn);
		if (code.size() == method.instructions.size()) return;
		method.instructions = new InsnList();
		for (AbstractInsnNode insn : code) method.instructions.add(insn);
	}

	/**
	 * Mixin only finds the private methods of a class if they still say that they are. {@link OpenGame} has changed that,
	 * and so have mods that joined after Mixin has read the class.
	 *
	 * @return how open they were
	 */
	private static Map<MethodNode, Integer> closeAgain(ClassNode node) {
		ClassInfo info = ClassInfo.forName(node.name);
		Map<MethodNode, Integer> closed = new HashMap<>();
		for (MethodNode method : node.methods) {
			int open = method.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED);
			if (info == null || open == 0) continue;
			ClassInfo.Method known = info.findMethod(method.name, method.desc, ClassInfo.INCLUDE_ALL | ClassInfo.INCLUDE_INITIALISERS);
			if (known == null || !known.isPrivate()) continue;
			method.access = method.access & ~open | Opcodes.ACC_PRIVATE;
			closed.put(method, open);
		}
		return closed;
	}

	/** Mixin remembers the names it had to invent, but in the next version of a class they may not be needed. */
	private void forgetNames(IMixinInfo mixin) throws ReflectiveOperationException {
		ClassInfo info = ClassInfo.fromCache(mixin.getClassRef());
		if (info == null) return;
		for (Object each : (Set<?>) fieldsOfClass.get(info)) {
			ClassInfo.Field field = (ClassInfo.Field) each;
			if (Names.isMixin(field.getName())) field.renameTo(field.getOriginalName());
		}
		for (ClassInfo.Method method : info.getMethods()) {
			if (!method.isSynthetic() && Names.isMixin(method.getName())) method.renameTo(method.getOriginalName());
		}
	}

	/**
	 * Mixin writes the calls of a static accessor when somebody uses it for the first time. By then its method in the class
	 * has to be known by the name it has there.
	 *
	 * @param names see {@link Names#change}
	 */
	void rename(IMixinInfo mixin, Map<String, String> names) {
		ClassInfo info = ClassInfo.fromCache(mixin.getClassRef());
		if (info == null) return;
		for (ClassInfo.Method method : info.getMethods()) {
			String name = method.isStatic() && Names.isMixin(method.getName()) ? names.get(method.getName() + method.getDesc()) : null;
			if (name != null) fix(method, name);
		}
	}

	/** Mixin invents another name for a method when it does not know that this one is final. */
	private static void fix(ClassInfo.Method method, String name) {
		method.renameTo(method.getOriginalName());
		method.conform(name);
	}

	/** @return what the static accessors of these mixins are called now, for {@link #restore} */
	Map<ClassInfo.Method, String> accessors(Collection<IMixinInfo> mixins) {
		Map<ClassInfo.Method, String> names = new IdentityHashMap<>();
		for (IMixinInfo mixin : mixins) {
			ClassInfo info = ClassInfo.fromCache(mixin.getClassRef());
			if (info == null) continue;
			for (ClassInfo.Method method : info.getMethods()) {
				if (method.isStatic() && method.isConformed() && Names.isMixin(method.getName())) names.put(method, method.getName());
			}
		}
		return names;
	}

	/** The class stays as it was, so its accessors do, too. */
	void restore(Map<ClassInfo.Method, String> accessors) {
		accessors.forEach(LateMixins::fix);
	}

	/** @return internal names of the classes that went through Mixin on their own since somebody has cleared this */
	Set<String> passed() {
		return passed;
	}

	private static String misfit(ClassNode node) {
		return "It does not fit into " + CodeChanger.shortName(node.name) + " next to the other mods";
	}

	@Override
	public boolean checkActive(MixinEnvironment environment) {
		return true;
	}

	/** Mixin starts to count again for each class. Names of mods that came earlier must not come up twice. */
	@Override
	public void preApply(ITargetClassContext context) {
		if (!applying) return;
		try {
			Object names = mapper.invoke(context.getClassInfo());
			nextMethod.setInt(names, round << 16);
			nextField.setInt(names, round << 16);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	@Override
	public void postApply(ITargetClassContext context) {
	}

	@Override
	public void export(MixinEnvironment env, String name, boolean force, ClassNode classNode) {
	}
}
