package dev.qdhshamiro.livemods.engine.board;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Who has to move together. A mod cannot stay on without the mods it needs. */
public final class ModGraph {
	private final Map<String, ModNode> nodes = new LinkedHashMap<>();

	public ModGraph(Collection<ModNode> mods) {
		for (ModNode mod : mods) nodes.put(mod.id(), mod);
	}

	/** @return null if there is no such mod */
	public ModNode get(String modId) {
		return nodes.get(modId);
	}

	/** The mod, everything that needs it, and what came inside their jars and has no other use. */
	public Set<String> offWith(String modId, Predicate<String> isOn) {
		Set<String> off = new LinkedHashSet<>();
		Deque<ModNode> open = new ArrayDeque<>();
		open.add(nodes.get(modId));
		while (!open.isEmpty()) {
			ModNode mod = open.poll();
			if (mod.alwaysOn() || !off.add(mod.id())) continue;
			for (ModNode other : nodes.values()) {
				if (isOn.test(other.id()) && needs(other, mod)) open.add(other);
			}
		}
		for (boolean grew = true; grew;) {
			grew = false;
			for (ModNode inner : nodes.values()) {
				if (off.contains(inner.id()) || inner.alwaysOn() || inner.shared() || !isOn.test(inner.id())) continue;
				if (off.contains(inner.parent()) && !isNeeded(inner, off, isOn)) grew |= off.add(inner.id());
			}
		}
		return Collections.unmodifiableSet(off);
	}

	/** The mod, everything it needs, and what came inside their jars. */
	public Set<String> onWith(String modId, Predicate<String> isOn) {
		Set<String> on = new LinkedHashSet<>();
		Deque<ModNode> open = new ArrayDeque<>();
		open.add(nodes.get(modId));
		while (!open.isEmpty()) {
			ModNode mod = open.poll();
			if (mod.alwaysOn() || isOn.test(mod.id()) || !on.add(mod.id())) continue;
			for (ModNode other : nodes.values()) {
				if (needs(mod, other) || mod.id().equals(other.parent())) open.add(other);
			}
		}
		return Collections.unmodifiableSet(on);
	}

	/** Everything the loader cannot start any more without the jar of this mod, on or off, itself included. */
	public Set<String> goneWith(String modId) {
		Set<String> gone = new LinkedHashSet<>();
		Deque<ModNode> open = new ArrayDeque<>();
		open.add(nodes.get(modId));
		while (!open.isEmpty()) {
			ModNode mod = open.poll();
			if (!gone.add(mod.id())) continue;
			for (ModNode other : nodes.values()) {
				if (other.alwaysOn()) continue;
				if (needs(other, mod) || mod.id().equals(other.parent()) && !other.shared()) open.add(other);
			}
		}
		return Collections.unmodifiableSet(gone);
	}

	private boolean isNeeded(ModNode mod, Set<String> off, Predicate<String> isOn) {
		return nodes.values().stream().anyMatch(other -> !off.contains(other.id()) && isOn.test(other.id()) && needs(other, mod));
	}

	private static boolean needs(ModNode mod, ModNode other) {
		return mod != other && !Collections.disjoint(mod.needs(), other.names());
	}
}
