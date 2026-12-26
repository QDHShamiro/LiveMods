package dev.qdhshamiro.livemods.part;

//? if >=1.21.6 {
import java.util.BitSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.impl.client.rendering.hud.HudElementRegistryImpl;

import net.minecraft.resources.Identifier;

import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/** Elements mods add to the HUD, replace there or remove from it. Checked while drawing, so nothing has to move. */
public final class HudSwitch {
	//? if <26.4 {
	private static final HudElement NOTHING = (graphics, tick) -> {
	};
	//?} else {
	/*private static final HudElement NOTHING = graphics -> {
	};
	*///?}
	private static final Map<Identifier, Set<Integer>> REMOVED_BY = new ConcurrentHashMap<>();
	private static final Map<Identifier, Integer> ADDED_BY = new ConcurrentHashMap<>();

	private HudSwitch() {
	}

	public static HudElement added(HudElement element) {
		return choose(ModOwners.ofObject(ModOwners.remember(element)), element, NOTHING);
	}

	public static Function<HudElement, HudElement> replacing(Function<HudElement, HudElement> replacer) {
		int gate = ModOwners.ofObject(ModOwners.remember(replacer));
		// the replacer of a replaced copy must not even be asked
		return before -> gate >= 0 && Gates.isRetired(gate) ? before : choose(gate, replacer.apply(before), before);
	}

	public static void named(Identifier id) {
		ADDED_BY.put(id, ModOwners.ofCaller());
	}

	/** Takes the elements of these mods off the HUD, their names become free. */
	static void forget(BitSet gates) {
		Set<Identifier> gone = ADDED_BY.entrySet().stream().filter(added -> added.getValue() >= 0 && gates.get(added.getValue()))
				.map(Map.Entry::getKey).collect(Collectors.toSet());
		gone.forEach(ADDED_BY::remove);
		HudElementRegistryImpl.ROOT_ELEMENTS.values().forEach(root -> root.layers().removeIf(layer -> gone.contains(layer.id())));
	}

	public static void removing(Identifier id) {
		REMOVED_BY.computeIfAbsent(id, any -> ConcurrentHashMap.newKeySet()).add(ModOwners.ofCaller());
	}

	/** @return whether one of the mods that removed it is on */
	public static boolean isRemoved(Identifier id) {
		return REMOVED_BY.getOrDefault(id, Set.of(ModOwners.UNKNOWN)).stream().anyMatch(gate -> gate < 0 || Gates.on(gate));
	}

	private static HudElement choose(int gate, HudElement on, HudElement off) {
		if (gate < 0) return on;
		//? if <26.4
		return (graphics, tick) -> (Gates.on(gate) ? on : off).render(graphics, tick);
		//? else
		//return graphics -> (Gates.on(gate) ? on : off).extractRenderState(graphics);
	}
}
//?}
