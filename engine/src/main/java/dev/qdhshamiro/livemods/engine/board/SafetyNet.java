package dev.qdhshamiro.livemods.engine.board;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;

import net.fabricmc.loader.api.FabricLoader;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/**
 * Keeps the game going if a mod that has changed while it runs leads to an error: then this change is taken back. Errors
 * that have nothing to do with a change are none of our business, the game ends like it would without LiveMods.
 */
public final class SafetyNet {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	/** An error this soon after a change most likely comes from it, even if no code of the mod is part of it. */
	private static final long FRESH = TimeUnit.SECONDS.toNanos(30);
	/** Mods that have changed within this time of each other did so together. */
	private static final long TOGETHER = TimeUnit.SECONDS.toNanos(2);
	/** So long another thread may still stumble over what was taken back. */
	private static final long AFTERWARDS = TimeUnit.SECONDS.toNanos(5);
	/** Further out everything belongs to the big loop of the game, where many mods have hooks. */
	private static final int NEAR = 6;

	/** When the player has last moved each mod. */
	private static final Map<String, Long> CHANGED = new ConcurrentHashMap<>();
	private static volatile Long caught;
	private static boolean another;
	private static Consumer<String> news = text -> {
	};
	static LongSupplier clock = System::nanoTime;

	private SafetyNet() {
	}

	/** @param player gets to know what was taken back */
	public static void tell(Consumer<String> player) {
		news = player;
	}

	static void changed(Set<String> mods) {
		long now = clock.getAsLong();
		mods.forEach(mod -> CHANGED.put(mod, now));
	}

	/**
	 * Tells any other thread at once whether it can go on after this error, without a wait for the main thread. That one has
	 * to call {@link #holds} as soon as it can.
	 */
	public static boolean canHold(Throwable problem) {
		long now = clock.getAsLong();
		return isAfterwards(now) || !guilty(problem, now).isEmpty();
	}

	/**
	 * Has to run on the main thread of the game, between two ticks.
	 *
	 * @return whether the game can go on after this error
	 */
	public static boolean holds(Throwable problem) {
		synchronized (SwitchBoard.class) {
			long now = clock.getAsLong();
			Set<String> guilty = guilty(problem, now);
			Set<String> off = new LinkedHashSet<>();
			Set<String> on = new LinkedHashSet<>();
			for (String mod : guilty) {
				boolean wasOn = Gates.isOn(mod);
				(wasOn ? off : on).addAll(SwitchBoard.set(mod, !wasOn).moved());
			}
			// nobody gets a second chance, not even one that cannot be switched
			List.of(guilty, off, on).forEach(CHANGED.keySet()::removeAll);
			if (off.isEmpty() && on.isEmpty()) {
				if (!isAfterwards(now)) return false;
				if (!another) LOG.warn("Another error right after that, it most likely belongs to it", problem);
				another = true;
				return true;
			}
			caught = now;
			another = false;
			if (!off.isEmpty()) report(names(off) + " made an error and went off again, the game goes on. It may work after a restart", problem);
			if (!on.isEmpty()) report("The game had an error without " + names(on) + ", which went on again", problem);
			return true;
		}
	}

	private static boolean isAfterwards(long now) {
		Long last = caught;
		return last != null && now - last < AFTERWARDS;
	}

	private static void report(String text, Throwable problem) {
		LOG.error(text, problem);
		news.accept(text);
	}

	private static String names(Set<String> mods) {
		return mods.stream().map(id -> FabricLoader.getInstance().getModContainer(id).map(mod -> mod.getMetadata().getName()).orElse(id)).collect(Collectors.joining(", "));
	}

	private static Set<String> guilty(Throwable problem, long now) {
		Deque<StackTraceElement[]> traces = traces(problem);
		for (StackTraceElement[] trace : traces) {
			for (StackTraceElement frame : trace) {
				String mod = ownerOf(frame.getClassName());
				if (mod != null && CHANGED.containsKey(mod) && Gates.isOn(mod)) return Set.of(mod);
			}
		}
		if (isAfterwards(now)) return Set.of();
		long latest = CHANGED.values().stream().mapToLong(Long::longValue).max().orElse(now - FRESH);
		if (now - latest < FRESH) return CHANGED.entrySet().stream().filter(each -> latest - each.getValue() < TOGETHER).map(Map.Entry::getKey).collect(Collectors.toCollection(LinkedHashSet::new));
		for (StackTraceElement[] trace : traces) {
			Set<String> near = withHooks(trace);
			if (!near.isEmpty()) return near;
		}
		return Set.of();
	}

	/** The first reason is the best one, so it comes first. */
	private static Deque<StackTraceElement[]> traces(Throwable problem) {
		Deque<StackTraceElement[]> traces = new ArrayDeque<>();
		Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
		for (Throwable each = problem; each != null && seen.add(each); each = each.getCause()) traces.addFirst(each.getStackTrace());
		return traces;
	}

	private static String ownerOf(String className) {
		try {
			int gate = ModOwners.of(Class.forName(className, false, SafetyNet.class.getClassLoader()));
			return gate < 0 ? null : Gates.nameOf(gate);
		} catch (ClassNotFoundException | LinkageError hidden) {
			return null;
		}
	}

	/** Java leaves the hooks themselves out of the trace, but not the method of the game they are in. */
	private static Set<String> withHooks(StackTraceElement[] trace) {
		for (int i = 0; i < Math.min(trace.length, NEAR); i++) {
			String target = trace[i].getClassName();
			String method = trace[i].getMethodName() + "(";
			Set<String> mods = CHANGED.keySet().stream().filter(Gates::isOn)
					.filter(mod -> HookRegistry.of(mod).stream().anyMatch(hook -> hook.target().equals(target) && hook.method().startsWith(method))).collect(Collectors.toSet());
			if (!mods.isEmpty()) return mods;
		}
		return Set.of();
	}
}
