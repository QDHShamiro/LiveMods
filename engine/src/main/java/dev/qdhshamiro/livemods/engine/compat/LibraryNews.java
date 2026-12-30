package dev.qdhshamiro.livemods.engine.compat;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What a library got from new mods, in a map with all that it has, so that it can go through the new things alone. */
final class LibraryNews {
	private final Map<Object, Object> map;
	private final Map<Object, Object> before;

	/** @param map as it is before the new mods start */
	@SuppressWarnings("unchecked")
	LibraryNews(Map<?, ?> map) {
		this.map = (Map<Object, Object>) map;
		before = copy(map);
	}

	/** One that can change, also if the library has closed it. The lists in it are new, too. */
	static Map<Object, Object> copy(Map<?, ?> map) {
		Map<Object, Object> copy = new HashMap<>();
		map.forEach((key, value) -> copy.put(key, value instanceof Collection<?> all ? new ArrayList<>(all) : value));
		return copy;
	}

	/** The library sees only the new things as long as the action runs. */
	void only(Action action) throws ReflectiveOperationException {
		Map<Object, Object> all = new HashMap<>(map);
		Map<Object, Object> added = new HashMap<>();
		all.forEach((key, value) -> {
			Object rest = before.containsKey(key) ? without(value, before.get(key)) : value;
			if (rest != null) added.put(key, rest);
		});
		map.keySet().retainAll(added.keySet());
		map.putAll(added);
		try {
			action.run();
		} finally {
			map.putAll(all);
		}
	}

	/** @return null if nothing is new */
	private static Object without(Object value, Object old) {
		if (value == old) return null;
		if (value instanceof Object[] all) {
			List<Object> rest = without(List.of(all), List.of((Object[]) old));
			return rest.isEmpty() ? null : rest.toArray((Object[]) Array.newInstance(all.getClass().getComponentType(), 0));
		}
		if (value instanceof Collection<?> all) {
			List<Object> rest = without(all, (Collection<?>) old);
			return rest.isEmpty() ? null : rest;
		}
		return value;
	}

	private static List<Object> without(Collection<?> all, Collection<?> old) {
		Set<Object> known = Collections.newSetFromMap(new IdentityHashMap<>());
		known.addAll(old);
		List<Object> rest = new ArrayList<>(all);
		rest.removeAll(known);
		return rest;
	}

	interface Action {
		void run() throws ReflectiveOperationException;
	}
}
