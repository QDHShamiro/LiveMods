package dev.qdhshamiro.livemods.engine.compat;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;

/**
 * Sodium notes every chunk that comes or goes and draws only those. While it was off it noted nothing, so new chunks would
 * stay invisible. Its list is written again when it comes back.
 */
public final class SodiumChunks {
	/** The second one is from before 0.6. */
	private static final List<String> HOMES = List.of("net.caffeinemc.mods.sodium", "me.jellysquid.mods.sodium");
	/** Blocks and light have arrived. */
	private static final int ALL = 3;

	private SodiumChunks() {
	}

	/**
	 * @param level the world of the player
	 * @param loaded the chunks in it, x in the lower half and z in the upper
	 */
	public static void recount(Object level, long[] loaded) throws ReflectiveOperationException {
		for (String home : HOMES) {
			Class<?> holder = find(home + ".client.render.chunk.map.ChunkTrackerHolder");
			Object tracker = holder == null ? null : trackerOf(holder, level);
			if (tracker != null) rewrite(tracker, loaded);
		}
	}

	/**
	 * Asks Sodium, because Java does not know that a world has such a list if it is older than Sodium.
	 *
	 * @return null if this world has none
	 */
	private static Object trackerOf(Class<?> holder, Object level) throws ReflectiveOperationException {
		for (Method method : holder.getMethods()) {
			if (!method.getName().equals("get") || !Modifier.isStatic(method.getModifiers())) continue;
			try {
				return method.invoke(null, level);
			} catch (InvocationTargetException e) {
				if (e.getCause() instanceof ClassCastException) return null;
				throw new IllegalStateException(e.getCause());
			}
		}
		return holder.isInstance(level) ? call(holder.getMethod("sodium$getTracker"), level) : null;
	}

	private static void rewrite(Object tracker, long[] loaded) throws ReflectiveOperationException {
		Field known = tracker.getClass().getDeclaredField("chunkStatus");
		known.setAccessible(true);
		Method gone = tracker.getClass().getMethod("onChunkStatusRemoved", int.class, int.class, int.class);
		Method here = tracker.getClass().getMethod("onChunkStatusAdded", int.class, int.class, int.class);
		for (Object place : ((Map<?, ?>) known.get(tracker)).keySet().toArray()) tell(gone, tracker, (Long) place);
		for (long place : loaded) tell(here, tracker, place);
	}

	private static void tell(Method method, Object tracker, long place) throws ReflectiveOperationException {
		call(method, tracker, (int) place, (int) (place >>> Integer.SIZE), ALL);
	}

	private static Object call(Method method, Object owner, Object... values) throws ReflectiveOperationException {
		try {
			return method.invoke(owner, values);
		} catch (InvocationTargetException e) {
			throw new IllegalStateException(e.getCause());
		}
	}

	private static Class<?> find(String name) {
		try {
			return Class.forName(name);
		} catch (ClassNotFoundException e) {
			return null;
		}
	}
}
