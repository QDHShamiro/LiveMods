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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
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
import org.spongepowered.asm.service.ISyntheticClassInfo;
import org.spongepowered.asm.util.ReEntranceLock;

import dev.qdhshamiro.livemods.engine.boot.LiveEngine;
import dev.qdhshamiro.livemods.engine.boot.OpenGame;
import net.fabricmc.loader.impl.launch.FabricLauncher;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;

/** Lets Mixin take more mixins after the game has started. Mixin has no public way for that. */
final class LateMixins implements IExtension {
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
	private final Field launcher;
	private final Collection<?> pending;
	private final Set<?> registered;
	private final Map<?, ?> known;
	private final Set<?> allMixins;
	private final Field preparedMixins;
	private final Field pendingMixins;
	private final Method targets;
	private final Field mixinsOfClass;
	private final Field fieldsOfClass;
	private final Map<?, ?> innerClasses;
	private final Map<?, ?> innerNames;
	private final Map<?, ?> madeClasses;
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
		launcher = field(FabricLauncherBase.class, "launcher");
		Class<? extends IClassGenerator> inner = Class.forName(PACKAGE + "InnerClassGenerator").asSubclass(IClassGenerator.class);
		innerClasses = (Map<?, ?>) field(inner, "innerClasses").get(extensions.getGenerator(inner));
		innerNames = (Map<?, ?>) field(inner, "innerClassNames").get(extensions.getGenerator(inner));
		Object made = extensions.getSyntheticClassRegistry();
		madeClasses = (Map<?, ?>) field(made.getClass(), "classes").get(made);
		extensions.add(this);
		watch();
	}

	/** The loader gives every class to Mixin through here. */
	private void watch() throws ReflectiveOperationException {
		Object loader = OpenGame.loader();
		Field field = OpenGame.transformer(loader);
		Object current = field.get(loader);
		field.set(loader, Proxy.newProxyInstance(IMixinTransformer.class.getClassLoader(), new Class<?>[] {IMixinTransformer.class}, (proxy, method, arguments) -> {
			synchronized (transformer) {
				Object result = call(current, method, arguments);
				if (method.getName().equals("transformClassBytes")) passed.add(((String) arguments[0]).replace('.', '/'));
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

	/** Reads the configs, if they are not only paused. From now on their mixins go into every class that gets loaded. */
	List<IMixinConfig> add(List<MixinFile> files) throws NotLiveException {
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
				config.decorate(FabricUtil.KEY_MOD_ID, file.modId());
				config.decorate(FabricUtil.KEY_COMPATIBILITY, file.compatibility());
				added.add(config);
			}
			prepare();
			if (!configs.containsAll(added)) throw new NotLiveException("Its mixins do not fit this version of the game");
			return added;
		} catch (RuntimeException | Error e) { // Mixin has errors of its own
			remove(files);
			throw new NotLiveException("Its mixins cannot be read", e);
		} catch (NotLiveException e) {
			remove(files);
			throw e;
		}
	}

	/** Mixin refuses mixins for classes that are loaded. Those are what {@link Reshaper} is for, so nobody tells Mixin. */
	private void prepare() throws NotLiveException {
		try {
			FabricLauncher real = (FabricLauncher) launcher.get(null);
			launcher.set(null, Proxy.newProxyInstance(FabricLauncher.class.getClassLoader(), new Class<?>[] {FabricLauncher.class}, (proxy, method, arguments) -> {
				return method.getName().equals("isClassLoaded") ? false : call(real, method, arguments);
			}));
			busy.push(); // some mods have a class that decides about their mixins, and loading it must not start all of this again
			try {
				select.invoke(processor, environment);
			} finally {
				busy.pop();
				launcher.set(null, real);
			}
		} catch (InvocationTargetException e) {
			throw new NotLiveException("Its mixins do not fit this version of the game", e.getCause());
		} catch (IllegalAccessException e) {
			throw new NotLiveException("Mixin does not take new mixins", e);
		}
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
		Set<String> names = names(files);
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
					forgetInnerClasses(mixin);
				}
			}
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** A mixin that is read again is another one for Mixin. It would not get the classes inside of it, because the first one has them. */
	private void forgetInnerClasses(Object mixin) {
		Set<String> names = innerClasses.values().stream().map(ISyntheticClassInfo.class::cast)
				.filter(inner -> inner.getMixin() == mixin).map(ISyntheticClassInfo::getName).collect(Collectors.toSet());
		innerClasses.keySet().removeAll(names);
		innerNames.values().removeAll(names);
		madeClasses.keySet().removeAll(names);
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
			applying = false;
		}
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
