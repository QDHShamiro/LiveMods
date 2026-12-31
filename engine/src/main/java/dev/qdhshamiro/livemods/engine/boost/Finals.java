package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;

import org.objectweb.asm.Type;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

/**
 * Writes fields that Java takes for unchangeable: static final ones and those of records. Compiled code has the old value
 * inside, so every class that reads such a field goes through Java once more after that.
 */
final class Finals {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final ClassLoader GAME = Finals.class.getClassLoader();
	/** How often a mod gets all code to see a new value at once. After that everybody waits up to a second. */
	private static final int AT_ONCE = 20;
	private static final long PAUSE = 1000;

	/** By owner, name and desc. */
	private static final Map<String, Spot> CHANGED = new LinkedHashMap<>();
	/** How to get back to the values from before, the last one first. */
	private static final Deque<Undo> BEFORE = new ArrayDeque<>();
	/** By name and desc of a field the code that reaches it through {@link Links#member}, where Java does not show it. */
	private static final Map<String, Map<Class<?>, Class<?>>> LINKED = new HashMap<>();
	private static final List<BiConsumer<Object, Object>> LISTENERS = new CopyOnWriteArrayList<>();
	/** What they have heard since {@link #hold()}, the last one first. */
	private static final Deque<Swap> SWAPS = new ArrayDeque<>();
	/** Whose objects never change and only do what they were made for. */
	private static final Set<Class<?>> WORKERS = new HashSet<>();
	private static boolean held;
	private static int times;
	private static boolean isWaiting;

	private interface Undo {
		void run() throws Throwable;
	}

	/** Another object has taken the place of the one that the game had made for a static field. */
	private record Swap(Object old, Object next) {
		/** Never under the lock: a listener may wait for a thread that wants to write a value. */
		void tell() {
			for (BiConsumer<Object, Object> listener : LISTENERS) {
				try {
					listener.accept(old, next);
				} catch (RuntimeException | LinkageError e) {
					LOG.warn("Some part of the game still uses an old value", e);
				}
			}
		}

		Swap back() {
			return new Swap(next, old);
		}
	}

	/** What Java only shows to itself. */
	private static final class Java {
		static final Lookup ALL;
		static final MethodHandle CONSTANTS;
		static final MethodHandle SIZE;
		static final MethodHandle KIND;
		static final MethodHandle MEMBER;
		private static final int FIELD = 9;
		private static final int METHOD = 10;

		static {
			try {
				Boost.open(Lookup.class);
				Field all = Lookup.class.getDeclaredField("IMPL_LOOKUP");
				all.setAccessible(true);
				ALL = (Lookup) all.get(null);
				Class<?> pool = Class.forName("jdk.internal.reflect.ConstantPool");
				CONSTANTS = ALL.findVirtual(Class.class, "getConstantPool", MethodType.methodType(pool)).asType(MethodType.methodType(Object.class, Class.class));
				SIZE = ALL.findVirtual(pool, "getSize", MethodType.methodType(int.class)).asType(MethodType.methodType(int.class, Object.class));
				MethodHandle kind = ALL.findVirtual(pool, "getTagAt0", MethodType.methodType(byte.class, Object.class, int.class));
				MethodHandle inside = ALL.findGetter(pool, "constantPoolOop", Object.class);
				// kind(pool, inside(pool), index)
				KIND = MethodHandles.foldArguments(MethodHandles.permuteArguments(kind, MethodType.methodType(byte.class, Object.class, pool, int.class), 1, 0, 2), inside)
						.asType(MethodType.methodType(byte.class, Object.class, int.class));
				MEMBER = ALL.findVirtual(pool, "getMemberRefInfoAt", MethodType.methodType(String[].class, int.class)).asType(MethodType.methodType(String[].class, Object.class, int.class));
			} catch (ReflectiveOperationException e) {
				throw new ExceptionInInitializerError(e);
			}
		}
	}

	/** One field, or the same one of all objects. */
	private record Spot(Class<?> owner, String name, Class<?> type, boolean isFinal, MethodHandle get, MethodHandle set) {
		private static final MethodHandle WRITE;
		private static final MethodHandle AGAIN;

		static {
			try {
				WRITE = MethodHandles.lookup().findVirtual(Spot.class, "write", MethodType.methodType(void.class, Object.class, Object.class));
				AGAIN = MethodHandles.lookup().findVirtual(Spot.class, "again", MethodType.methodType(void.class, Object.class));
			} catch (ReflectiveOperationException e) {
				throw new ExceptionInInitializerError(e);
			}
		}

		static Spot of(Class<?> owner, String name, Class<?> type, boolean isStatic) throws ReflectiveOperationException {
			MethodHandle get = isStatic ? MethodHandles.dropArguments(Java.ALL.findStaticGetter(owner, name, type), 0, Object.class) : Java.ALL.findGetter(owner, name, type);
			MethodHandle set = isStatic ? MethodHandles.dropArguments(Java.ALL.findStaticSetter(owner, name, type), 0, Object.class) : Java.ALL.findSetter(owner, name, type);
			return new Spot(owner, name, type, Modifier.isFinal(owner.getDeclaredField(name).getModifiers()),
					get.asType(MethodType.methodType(Object.class, Object.class)), set.asType(MethodType.methodType(void.class, Object.class, Object.class)));
		}

		void write(Object object, Object value) throws Throwable {
			synchronized (Finals.class) {
				if (held) {
					Object before = get.invokeExact(object);
					// without the braces Java takes it for a call that returns something, and that fails
					BEFORE.push(() -> {
						set.invokeExact(object, before);
					});
				}
				set.invokeExact(object, value);
				// the next class may ask for a new constant by its name at once
				if (isValues()) forgetConstants(owner);
				if (isFinal) changed(this);
			}
		}

		/** The statement of the game that prepares a static field has run once more. */
		void again(Object value) throws Throwable {
			Object old = (Object) get.invokeExact((Object) null);
			Object next = filled(value, old);
			write(null, next);
			if (old == next || old == null || next == null || type.isPrimitive()) return;
			takeOver(old, next);
			Swap swap = new Swap(old, next);
			synchronized (Finals.class) {
				if (held) SWAPS.push(swap);
			}
			swap.tell();
		}

		String key() {
			return name + ' ' + Type.getDescriptor(type);
		}

		/** Whether this is the list of all constants of an enum. */
		boolean isValues() {
			return owner.isEnum() && type == owner.arrayType();
		}
	}

	private Finals() {
	}

	static void knowWorker(Class<?> type) {
		WORKERS.add(type);
	}

	/** Tells that a class has linked itself with a field. */
	static synchronized void reads(Class<?> reader, Class<?> owner, String name, String desc) {
		LINKED.computeIfAbsent(name + ' ' + desc, key -> new WeakHashMap<>()).put(reader, owner);
	}

	/** Whether this Java lets LiveMods do it. */
	static boolean isReady() {
		try {
			return Boost.isOn() && Java.ALL != null;
		} catch (LinkageError e) {
			LOG.debug("Fixed values of the game need a restart", e);
			return false;
		}
	}

	/** @return takes the object, unless the field is static, and the new value */
	static MethodHandle setter(Class<?> owner, String name, Class<?> type, boolean isStatic) throws ReflectiveOperationException {
		MethodHandle write = Spot.WRITE.bindTo(Spot.of(owner, name, type, isStatic));
		return isStatic ? MethodHandles.insertArguments(write, 0, (Object) null).asType(MethodType.methodType(void.class, type)) : write.asType(MethodType.methodType(void.class, owner, type));
	}

	/** @return takes the new value of a static field. What the game has collected in the old one stays */
	static MethodHandle again(Class<?> owner, String name, Class<?> type) throws ReflectiveOperationException {
		return Spot.AGAIN.bindTo(Spot.of(owner, name, type, true)).asType(MethodType.methodType(void.class, type));
	}

	/** @see LateMods#whenReplaced */
	static void whenReplaced(BiConsumer<Object, Object> listener) {
		LISTENERS.add(listener);
	}

	/** The game has put things into the old list since it was made. */
	@SuppressWarnings("unchecked")
	private static Object filled(Object next, Object old) {
		if (next == old || old == null) return next;
		try {
			if (next instanceof Map<?, ?> map && old instanceof Map<?, ?> before && map.isEmpty()) ((Map<Object, Object>) map).putAll(before);
			else if (next instanceof Collection<?> list && old instanceof Collection<?> before && list.isEmpty()) ((Collection<Object>) list).addAll(before);
			return next;
		} catch (RuntimeException e) {
			LOG.info("A list of the game stays as it is: {}", e.toString());
			return old;
		}
	}

	/**
	 * An object that only holds on to what it was made from, like the packet codecs of the game. Others have kept the old
	 * one, so it does from now on what the new one does.
	 */
	private static void takeOver(Object old, Object next) throws Throwable {
		Class<?> type = old.getClass();
		boolean isWorker = WORKERS.stream().anyMatch(each -> each.isInstance(old));
		if (type != next.getClass() || type.isHidden() || !isWorker && type.getSuperclass() != Object.class) return;
		List<Spot> spots = new ArrayList<>();
		for (Class<?> each = type; each != Object.class; each = each.getSuperclass()) {
			if (each.getClassLoader() != GAME) return;
			for (Field field : each.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers())) continue;
				if (!isWorker && !field.isSynthetic() || !Modifier.isFinal(field.getModifiers())) return;
				Spot spot = Spot.of(each, field.getName(), field.getType(), false);
				// it has the old one inside, and would only ask itself
				Object inside = (Object) spot.get.invokeExact(next);
				if (inside == old) return;
				// nobody has such a field in the code as a fixed value
				spots.add(new Spot(each, spot.name, spot.type, false, spot.get, spot.set));
			}
		}
		for (Spot spot : spots) spot.write(old, (Object) spot.get.invokeExact(next));
	}

	/** From here on code may see old values, until {@link #release()}. */
	static synchronized void hold() {
		held = true;
	}

	/** From here on all code sees the new values. */
	static synchronized void release() {
		held = false;
		BEFORE.clear();
		SWAPS.clear();
		showAll();
	}

	/** Like {@link #release()}, but with the values from before. */
	static void undo() {
		List<Swap> swaps;
		synchronized (Finals.class) {
			held = false;
			while (!BEFORE.isEmpty()) {
				try {
					BEFORE.pop().run();
				} catch (Throwable e) {
					LOG.error("A value of the game stays changed", e);
				}
			}
			swaps = List.copyOf(SWAPS);
			SWAPS.clear();
			showAll();
		}
		for (Swap each : swaps) each.back().tell();
	}

	private static void changed(Spot spot) {
		CHANGED.put(spot.owner.getName() + ' ' + spot.key(), spot);
		if (held || isWaiting) return;
		if (times++ < AT_ONCE) {
			showAll();
			return;
		}
		isWaiting = true;
		Thread later = new Thread(() -> {
			try {
				Thread.sleep(PAUSE);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			synchronized (Finals.class) {
				isWaiting = false;
				if (!held) showAll();
			}
		}, "LiveMods values");
		later.setDaemon(true);
		later.start();
	}

	private static void showAll() {
		if (CHANGED.isEmpty()) return;
		List<Spot> spots = List.copyOf(CHANGED.values());
		CHANGED.clear();
		try {
			long start = System.nanoTime();
			Set<Class<?>> readers = readers(spots);
			Set<Class<?>> again = new HashSet<>();
			boolean moved = false;
			for (Class<?> reader : readers) {
				if (!reader.isHidden()) again.add(reader);
				else if (World.current().renew(reader, again)) moved = true;
			}
			if (moved) Links.refresh();
			Boost.again(again);
			LOG.debug("{} classes see the new values of {} fields after {} ms", again.size(), spots.size(), (System.nanoTime() - start) / 1_000_000);
		} catch (Throwable e) {
			LOG.error("Some code of the game may still use old values", e);
		}
	}

	/** Everybody who has one of these fields in the code, found by what Java keeps for each class. */
	private static Set<Class<?>> readers(List<Spot> spots) throws Throwable {
		List<Class<?>> types = new ArrayList<>();
		for (Class<?> type : Boost.all()) {
			if (type.getClassLoader() == GAME && !type.isArray()) types.add(type);
		}
		// a child of the owner can be in the code instead
		Map<String, Set<String>> owners = new HashMap<>();
		Map<String, Class<?>> enums = new HashMap<>();
		for (Spot spot : spots) {
			Set<String> names = owners.computeIfAbsent(spot.key(), key -> new HashSet<>());
			for (Class<?> type : types) {
				if (spot.owner.isAssignableFrom(type)) names.add(Type.getInternalName(type));
			}
			if (spot.isValues()) enums.put(Type.getInternalName(spot.owner), spot.owner);
		}
		Set<Class<?>> readers = new HashSet<>();
		owners.forEach((key, names) -> LINKED.getOrDefault(key, Map.of()).forEach((reader, owner) -> {
			if (names.contains(Type.getInternalName(owner))) readers.add(reader);
		}));
		Map<Class<?>, Integer> switches = new HashMap<>();
		Map<String, Set<Class<?>>> numbers = new HashMap<>();
		for (Class<?> type : types) {
			Object constants = (Object) Java.CONSTANTS.invokeExact(type);
			int size = constants == null ? 0 : (int) Java.SIZE.invokeExact(constants);
			for (int i = 1; i < size; i++) {
				byte kind = (byte) Java.KIND.invokeExact(constants, i);
				if (kind == Java.FIELD) {
					String[] field = (String[]) Java.MEMBER.invokeExact(constants, i);
					if (owners.getOrDefault(field[1] + ' ' + field[2], Set.of()).contains(field[0])) readers.add(type);
					if (!enums.isEmpty() && field[2].equals("[I")) numbers.computeIfAbsent(field[0], key -> new HashSet<>()).add(type);
				} else if (kind == Java.METHOD && !enums.isEmpty() && type.isSynthetic()) {
					String[] method = (String[]) Java.MEMBER.invokeExact(constants, i);
					Class<?> values = method[1].equals("values") ? enums.get(method[0]) : null;
					if (values != null) switches.merge(type, count(values), Math::max);
				}
			}
		}
		for (Class<?> type : enums.values()) forgetConstants(type);
		for (var each : switches.entrySet()) {
			makeRoom(each.getKey(), each.getValue());
			readers.addAll(numbers.getOrDefault(Type.getInternalName(each.getKey()), Set.of()));
		}
		return readers;
	}

	private static int count(Class<?> type) throws Throwable {
		for (Field field : type.getDeclaredFields()) {
			if (field.isSynthetic() && field.getType() == type.arrayType()) return ((Object[]) Java.ALL.findStaticGetter(type, field.getName(), field.getType()).invoke()).length;
		}
		return 0;
	}

	/** Java remembers all constants of an enum after the first question. */
	static void forgetConstants(Class<?> type) throws Throwable {
		Java.ALL.findSetter(Class.class, "enumConstants", Object[].class).invoke(type, (Object[]) null);
		Java.ALL.findSetter(Class.class, "enumConstantDirectory", Map.class).invoke(type, (Map<?, ?>) null);
	}

	/** Each switch over an enum has a table with a place for every constant, in a class of its own. */
	private static void makeRoom(Class<?> table, int count) throws Throwable {
		for (Field field : table.getDeclaredFields()) {
			if (field.getType() != int[].class || !Modifier.isStatic(field.getModifiers())) continue;
			int[] numbers = (int[]) Java.ALL.findStaticGetter(table, field.getName(), int[].class).invoke();
			if (numbers != null && numbers.length < count) Java.ALL.findStaticSetter(table, field.getName(), int[].class).invoke(Arrays.copyOf(numbers, count));
		}
	}
}
