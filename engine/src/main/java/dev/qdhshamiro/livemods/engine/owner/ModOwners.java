package dev.qdhshamiro.livemods.engine.owner;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.impl.ModContainerImpl;

import dev.qdhshamiro.livemods.engine.boot.AlwaysOn;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.util.WeakIdentityMap;

/** Tells which mod a class or a running method belongs to. The loader notes the jar of the mod in every class it loads. */
public final class ModOwners {
	/** Belongs to a mod without a switch, for example Fabric API. */
	public static final int FIXED = -1;
	/** Not from the jar of a mod. It can still be the work of one, for example a lambda a mixin brought into the game. */
	public static final int UNKNOWN = -2;

	private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
	private static final Map<Path, Integer> BY_JAR = new ConcurrentHashMap<>();
	private static final Set<Integer> LIBRARIES = ConcurrentHashMap.newKeySet();
	private static final Map<String, Integer> BY_URL = new ConcurrentHashMap<>();
	private static final Map<String, Integer> BY_MERGED_METHOD = new ConcurrentHashMap<>();
	private static final WeakIdentityMap<Integer> BY_OBJECT = new WeakIdentityMap<>();
	private static final WeakIdentityMap<Integer> BY_WRAPPED = new WeakIdentityMap<>();
	/** Libraries that do not wear the badge of one. */
	private static final Set<String> UNMARKED = Set.of("malilib", "almanac", "kuma_api", "libipn");
	/** What a lambda or an inner class without a name took with it. Empty for every other class. */
	private static final ClassValue<List<Field>> CAPTURED = new ClassValue<>() {
		@Override
		protected List<Field> computeValue(Class<?> type) {
			return captured(type);
		}
	};
	private static final ClassValue<Integer> BY_CLASS = new ClassValue<>() {
		@Override
		protected Integer computeValue(Class<?> type) {
			CodeSource source = type.getProtectionDomain().getCodeSource();
			if (source == null || source.getLocation() == null) return UNKNOWN;
			return BY_URL.computeIfAbsent(source.getLocation().toExternalForm(), url -> ofJar(source.getLocation()));
		}
	};

	static {
		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			if (mod instanceof ModContainerImpl known && !mod.getMetadata().getType().equals("builtin")) {
				known.getCodeSourcePaths().forEach(jar -> add(jar, mod.getMetadata()));
			}
		}
	}

	private ModOwners() {
	}

	/** For jars that join while the game runs. Has to happen before their first class loads. */
	public static void add(Path jar, ModMetadata mod) {
		int gate = AlwaysOn.MODS.test(mod.getId()) ? FIXED : Gates.gateOf(mod.getId());
		if (gate != FIXED && isLibrary(mod)) LIBRARIES.add(gate);
		BY_JAR.put(real(jar), gate);
	}

	/** Libraries say so themselves, for the list of Mod Menu. */
	private static boolean isLibrary(ModMetadata mod) {
		if (UNMARKED.contains(mod.getId())) return true;
		if (!(mod.getCustomValue("modmenu") instanceof CustomValue.CvObject about) || !(about.get("badges") instanceof CustomValue.CvArray badges)) return false;
		for (CustomValue badge : badges) {
			if (badge.getType() == CustomValue.CvType.STRING && badge.getAsString().equals("library")) return true;
		}
		return false;
	}

	/** Remembers that a mixin put this method into a class of the game. */
	public static void merged(String className, String method, String desc, int gate) {
		BY_MERGED_METHOD.put(className + '#' + method + desc, gate);
	}

	/** The same method now runs in another class. */
	public static void moved(String className, String method, String desc, String newClass, String newDesc) {
		Integer gate = BY_MERGED_METHOD.get(className + '#' + method + desc);
		if (gate != null) BY_MERGED_METHOD.put(newClass + '#' + method + newDesc, gate);
	}

	/** @return a gate, {@link #FIXED} or {@link #UNKNOWN} */
	public static int of(Class<?> type) {
		return BY_CLASS.get(type);
	}

	/**
	 * Like {@link #of(Class)}, but also for things that carry a class of the game and were handed to {@link #remember},
	 * and for the callbacks a library wraps around those of another mod.
	 */
	public static int ofObject(Object thing) {
		int gate = of(thing.getClass());
		if (gate == UNKNOWN) {
			Integer known = BY_OBJECT.get(thing);
			return known == null ? UNKNOWN : known;
		}
		if (!LIBRARIES.contains(gate) || CAPTURED.get(thing.getClass()).isEmpty()) return gate;
		Integer wrapped = BY_WRAPPED.get(thing);
		if (wrapped == null) {
			int inside = ofCaptured(thing, 3);
			wrapped = inside == UNKNOWN ? gate : inside;
			BY_WRAPPED.put(thing, wrapped);
		}
		return wrapped;
	}

	/**
	 * A library that registers {@code x -> callback.run()} does it in the name of whoever made the callback. What all
	 * mods share takes nothing of a mod with it and stays the work of the library.
	 *
	 * @return the gate of the mod whose thing was taken along, or {@link #UNKNOWN}
	 */
	private static int ofCaptured(Object wrapper, int depth) {
		for (Field field : CAPTURED.get(wrapper.getClass())) {
			Object value;
			try {
				value = field.get(wrapper);
			} catch (IllegalAccessException closed) {
				continue;
			}
			if (value == null) continue;
			int gate = of(value.getClass());
			if (gate == UNKNOWN) {
				Integer known = BY_OBJECT.get(value);
				if (known != null) return known;
			} else if (gate >= 0 && !LIBRARIES.contains(gate)) {
				return gate;
			} else if (gate >= 0 && depth > 1) {
				int inside = ofCaptured(value, depth - 1);
				if (inside != UNKNOWN) return inside;
			}
		}
		return UNKNOWN;
	}

	private static List<Field> captured(Class<?> type) {
		String name = type.getName();
		if (!type.isHidden() && !type.isSynthetic() && !name.substring(name.lastIndexOf('$') + 1).matches("\\d+")) return List.of();
		List<Field> fields = new ArrayList<>();
		try {
			for (Field field : type.getDeclaredFields()) {
				if (!Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive() && field.trySetAccessible()) fields.add(field);
			}
		} catch (LinkageError aTypeThatIsNotThere) {
			return List.of();
		}
		return List.copyOf(fields);
	}

	/** Has to be called while the mod that made this is still among the callers. */
	public static <T> T remember(T thing) {
		if (thing != null && of(thing.getClass()) == UNKNOWN) note(thing, ofCaller());
		return thing;
	}

	/** Like {@link #remember}, for a thing of the game whose constructor is still running. */
	public static <T> T rememberNew(T thing) {
		if (of(thing.getClass()) == UNKNOWN) note(thing, ofCaller(frame -> !frame.getDeclaringClass().isInstance(thing)));
		return thing;
	}

	private static void note(Object thing, int gate) {
		if (gate >= 0) BY_OBJECT.put(thing, gate);
	}

	/** @return whether one of these mods made it */
	public static boolean isFrom(Object thing, BitSet gates) {
		int gate = ofObject(thing);
		return gate >= 0 && gates.get(gate);
	}

	/** Like {@link #isOn}, but new mods that start right now in this thread count as well. */
	public static boolean isOnOrStarting(Object thing) {
		int gate = ofObject(thing);
		return gate < 0 || Gates.on(gate);
	}

	/** Things nobody claims are always on. */
	public static boolean isOn(Object thing) {
		int gate = ofObject(thing);
		return gate < 0 || Gates.isOpen(gate);
	}

	/**
	 * Looks past Java, Fabric API and mods that are libraries, unless nobody else is there. Code of the game ends the
	 * search, what it does is not the work of a mod that happens to be further out.
	 *
	 * @return the gate of the mod that is calling, or {@link #UNKNOWN}
	 */
	public static int ofCaller() {
		return ofCaller(frame -> true);
	}

	private static int ofCaller(Predicate<StackWalker.StackFrame> counts) {
		return WALKER.walk(frames -> {
			int library = UNKNOWN;
			for (Iterator<StackWalker.StackFrame> each = frames.filter(counts).iterator(); each.hasNext();) {
				StackWalker.StackFrame frame = each.next();
				int gate = of(frame);
				if (gate == FIXED || gate == UNKNOWN && frame.getDeclaringClass().getClassLoader() != ModOwners.class.getClassLoader()) continue;
				if (gate == UNKNOWN) break;
				if (!LIBRARIES.contains(gate)) return gate;
				if (library == UNKNOWN) library = gate;
			}
			return library;
		});
	}

	private static int of(StackWalker.StackFrame frame) {
		int gate = of(frame.getDeclaringClass());
		if (gate != UNKNOWN) return gate;
		return BY_MERGED_METHOD.getOrDefault(frame.getClassName() + '#' + frame.getMethodName() + frame.getDescriptor(), UNKNOWN);
	}

	private static int ofJar(URL url) {
		try {
			return BY_JAR.getOrDefault(real(Path.of(url.toURI())), UNKNOWN);
		} catch (URISyntaxException | IllegalArgumentException | FileSystemNotFoundException notAFile) {
			return UNKNOWN;
		}
	}

	private static Path real(Path path) {
		try {
			return path.toRealPath();
		} catch (IOException e) {
			return path.toAbsolutePath().normalize();
		}
	}
}
