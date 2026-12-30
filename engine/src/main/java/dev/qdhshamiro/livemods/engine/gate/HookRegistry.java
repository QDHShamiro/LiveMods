package dev.qdhshamiro.livemods.engine.gate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Every hook seen so far. Classes load lazily, so the list grows while the game runs. */
public final class HookRegistry {
	private static volatile Map<String, List<Hook>> byMod = new ConcurrentHashMap<>();
	private static final AtomicInteger NEXT = new AtomicInteger();

	private HookRegistry() {
	}

	static int nextId() {
		return NEXT.getAndIncrement();
	}

	static void add(Hook hook) {
		byMod.computeIfAbsent(hook.modId(), id -> Collections.synchronizedList(new ArrayList<>())).add(hook);
	}

	/** Whether nobody knows for one of the hooks in this class which method of the game calls it. */
	static boolean hasLost(String target) {
		for (List<Hook> hooks : byMod.values()) {
			synchronized (hooks) {
				if (hooks.stream().anyMatch(hook -> isLost(hook, target))) return true;
			}
		}
		return false;
	}

	/** @param into finds the methods of the game that call the one with this name and descriptor */
	static void find(String target, Function<String, List<String>> into) {
		for (List<Hook> hooks : byMod.values()) {
			synchronized (hooks) {
				hooks.replaceAll(hook -> !isLost(hook, target) ? hook : new Hook(hook.id(), hook.modId(), hook.mixin(), target, hook.method(), into.apply(hook.method()), hook.kind(), hook.outcome(), hook.note()));
			}
		}
	}

	private static boolean isLost(Hook hook, String target) {
		return hook.into().isEmpty() && hook.target().equals(target);
	}

	/** The hooks are now known by another name of their mod. */
	public static void rename(String modId, String to) {
		List<Hook> hooks = byMod.remove(modId);
		if (hooks == null) return;
		synchronized (hooks) {
			hooks.forEach(hook -> add(new Hook(hook.id(), to, hook.mixin(), hook.target(), hook.method(), hook.into(), hook.kind(), hook.outcome(), hook.note())));
		}
	}

	public static List<Hook> of(String modId) {
		List<Hook> hooks = byMod.get(modId);
		if (hooks == null) return List.of();
		synchronized (hooks) {
			return List.copyOf(hooks);
		}
	}

	/** @return every hook by the id of its mod, good for {@link #reset(Map)} */
	public static Map<String, List<Hook>> all() {
		return byMod.keySet().stream().filter(modId -> !of(modId).isEmpty()).collect(Collectors.toMap(modId -> modId, HookRegistry::of));
	}

	/** Forgets what came after {@link #all()}. No class may go through Mixin meanwhile. */
	public static void reset(Map<String, List<Hook>> hooks) {
		Map<String, List<Hook>> all = new ConcurrentHashMap<>();
		hooks.forEach((modId, list) -> all.put(modId, Collections.synchronizedList(new ArrayList<>(list))));
		byMod = all;
	}

	/** Like {@link #reset(Map)}, but only for the hooks in these classes. */
	public static void reset(Map<String, List<Hook>> hooks, Set<String> targets) {
		targets.forEach(HookRegistry::forget);
		hooks.forEach((modId, list) -> list.stream().filter(hook -> targets.contains(hook.target())).forEach(HookRegistry::add));
	}

	/** For a class that goes through Mixin once more, otherwise its hooks would be here twice. */
	public static void forget(String target) {
		for (List<Hook> hooks : byMod.values()) hooks.removeIf(hook -> hook.target().equals(target));
	}

	/** Hooks that keep this mod from being switched off cleanly. */
	public static List<Hook> open(String modId) {
		return of(modId).stream().filter(hook -> hook.outcome() == Hook.Outcome.OPEN).toList();
	}

	/** Whether the game would crash if this mod went off or on now. */
	public static boolean isStuck(String modId) {
		return of(modId).stream().anyMatch(hook -> hook.outcome() == Hook.Outcome.STUCK);
	}

	/** Whether this mod keeps things of the world in place of the game, so that both only know the same in a world that opens anew. */
	public static boolean keepsWorld(String modId) {
		return of(modId).stream().anyMatch(hook -> hook.outcome() == Hook.Outcome.TAKEN);
	}

	/** How often code of this mod ran behind its gates, counted only with {@code -Dlivemods.trace=true}. */
	public static long runs(String modId) {
		return of(modId).stream().filter(hook -> hook.outcome() != Hook.Outcome.KEPT).mapToLong(hook -> Gates.runs(hook.id())).sum();
	}
}
