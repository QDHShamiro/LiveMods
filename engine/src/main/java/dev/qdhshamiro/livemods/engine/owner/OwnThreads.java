package dev.qdhshamiro.livemods.engine.owner;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import dev.qdhshamiro.livemods.engine.gate.Gates;

/** Finds the threads that a mod has started for itself. No switch reaches them, they end when the mod wants it. */
public final class OwnThreads {
	private static final ClassLoader GAME = OwnThreads.class.getClassLoader();

	private OwnThreads() {
	}

	/**
	 * Any thread may ask. The game stands still for a moment, so not in every frame. Threads that wait for work without any
	 * code of the mod do not count.
	 *
	 * @return the names of the threads by the id of their mod, only for these mods
	 */
	public static Map<String, List<String>> of(Collection<String> mods) {
		if (mods.isEmpty()) return Map.of();
		Map<Integer, String> gates = mods.stream().distinct().collect(Collectors.toMap(Gates::gateOf, mod -> mod));
		return Thread.getAllStackTraces().entrySet().stream().map(running -> Map.entry(ownerOf(running.getKey(), running.getValue()), running.getKey().getName()))
				.filter(running -> gates.containsKey(running.getKey()))
				.collect(Collectors.groupingBy(running -> gates.get(running.getKey()), TreeMap::new,
						Collectors.collectingAndThen(Collectors.toList(), names -> names.stream().map(Map.Entry::getValue).sorted().toList())));
	}

	/** Whose code is the first in there after Java and Fabric. The game can be in the middle of a mod without being its thread. */
	private static int ownerOf(Thread thread, StackTraceElement[] calls) {
		int owner = ModOwners.of(thread.getClass());
		for (int i = calls.length - 1; i >= 0 && owner < 0; i--) {
			Class<?> type = loaded(calls[i].getClassName());
			if (type == null || type.getClassLoader() != GAME) continue;
			owner = ModOwners.of(type);
			if (owner == ModOwners.UNKNOWN) break;
		}
		return owner;
	}

	/** A class that is running is there already. */
	private static Class<?> loaded(String name) {
		try {
			return Class.forName(name, false, GAME);
		} catch (ClassNotFoundException | LinkageError hidden) {
			return null;
		}
	}
}
