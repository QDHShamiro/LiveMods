package dev.qdhshamiro.livemods.engine.gate;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Some mods empty a field of the game in each new object, because they have something better. If such a mod has joined a
 * running game, that is kept here, and the game gets it back when the mod goes off.
 */
public final class Taken {
	private static final Set<String> LATE = ConcurrentHashMap.newKeySet();
	private static final Map<Class<?>, Map<String, Field>> FIELDS = new ConcurrentHashMap<>();
	private static final int FEW = 1024;

	private static List<Thing> things = new ArrayList<>();
	/** From this many on it is worth a look which objects are gone. */
	private static int many = FEW;

	private record Thing(WeakReference<Object> owner, Field field, Object value, int gate) {
		/** Changes nothing if somebody has written something else meanwhile. */
		void swap(Object from, Object to) {
			Object object = owner.get();
			try {
				if (object != null && field.get(object) == from) field.set(object, to);
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	private Taken() {
	}

	/** The mod was not there when the game started. This has to be known before its hooks go into a class. */
	public static void joins(String modId) {
		LATE.add(modId);
	}

	static boolean isLate(String modId) {
		return LATE.contains(modId);
	}

	/**
	 * Called by transformed code instead of writing null into the field.
	 *
	 * @param nothing null, which is on the stack already
	 * @param type    the class that has the field
	 */
	public static void take(Object owner, Object nothing, Class<?> type, String name, int gate) {
		if (!Gates.on(gate)) return;
		Field field = FIELDS.computeIfAbsent(type, key -> new ConcurrentHashMap<>()).computeIfAbsent(name, key -> open(type, key));
		try {
			Object value = field.get(owner);
			if (value == null) return;
			add(new Thing(new WeakReference<>(owner), field, value, gate));
			field.set(owner, null);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Field open(Class<?> type, String name) {
		try {
			Field field = type.getDeclaredField(name);
			field.setAccessible(true);
			return field;
		} catch (NoSuchFieldException e) {
			throw new IllegalStateException(e);
		}
	}

	private static synchronized void add(Thing thing) {
		if (things.size() >= many) {
			things.removeIf(each -> each.owner.get() == null);
			many = Math.max(FEW, things.size() * 2);
		}
		things.add(thing);
	}

	static synchronized void giveBack(int gate) {
		for (Thing each : things) {
			if (each.gate == gate) each.swap(null, each.value);
		}
	}

	static synchronized void takeAgain(int gate) {
		for (Thing each : things) {
			if (each.gate == gate) each.swap(each.value, null);
		}
	}
}
