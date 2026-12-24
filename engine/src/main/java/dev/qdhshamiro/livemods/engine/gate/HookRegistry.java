package dev.qdhshamiro.livemods.engine.gate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Every hook seen so far. Classes load lazily, so the list grows while the game runs. */
public final class HookRegistry {
	private static final Map<String, List<Hook>> BY_MOD = new ConcurrentHashMap<>();
	private static final AtomicInteger NEXT = new AtomicInteger();

	private HookRegistry() {
	}

	static int nextId() {
		return NEXT.getAndIncrement();
	}

	static void add(Hook hook) {
		BY_MOD.computeIfAbsent(hook.modId(), id -> Collections.synchronizedList(new ArrayList<>())).add(hook);
	}

	public static List<Hook> of(String modId) {
		List<Hook> hooks = BY_MOD.get(modId);
		if (hooks == null) return List.of();
		synchronized (hooks) {
			return List.copyOf(hooks);
		}
	}

	/** Hooks that keep this mod from being switched off cleanly. */
	public static List<Hook> open(String modId) {
		return of(modId).stream().filter(hook -> hook.outcome() == Hook.Outcome.OPEN).toList();
	}

	/** How often code of this mod ran behind its gates, counted only with {@code -Dlivemods.trace=true}. */
	public static long runs(String modId) {
		return of(modId).stream().filter(hook -> hook.outcome() != Hook.Outcome.KEPT).mapToLong(hook -> Gates.runs(hook.id())).sum();
	}
}
