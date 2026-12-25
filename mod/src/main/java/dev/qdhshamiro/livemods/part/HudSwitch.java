package dev.qdhshamiro.livemods.part;

//? if >=1.21.6 {
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;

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

	private HudSwitch() {
	}

	public static HudElement added(HudElement element) {
		return choose(ModOwners.ofObject(ModOwners.remember(element)), element, NOTHING);
	}

	public static Function<HudElement, HudElement> replacing(Function<HudElement, HudElement> replacer) {
		int gate = ModOwners.ofObject(ModOwners.remember(replacer));
		return before -> choose(gate, replacer.apply(before), before);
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
