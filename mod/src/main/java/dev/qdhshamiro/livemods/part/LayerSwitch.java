package dev.qdhshamiro.livemods.part;

//? if >=1.21.4 <1.21.6 {
/*import java.util.function.Function;

import net.fabricmc.fabric.api.client.rendering.v1.IdentifiedLayer;

import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;

// The same as HudSwitch for the versions whose HUD has layers.
public final class LayerSwitch {
	private LayerSwitch() {
	}

	public static IdentifiedLayer added(IdentifiedLayer layer) {
		int gate = ModOwners.ofObject(ModOwners.remember(layer));
		// most of them are a class of Fabric around the code of the mod
		return choose(gate < 0 ? ModOwners.ofCaller() : gate, layer, nothing(layer));
	}

	public static Function<IdentifiedLayer, IdentifiedLayer> replacing(Function<IdentifiedLayer, IdentifiedLayer> replacer) {
		int gate = ModOwners.ofObject(ModOwners.remember(replacer));
		return before -> choose(gate, replacer.apply(before), before);
	}

	public static Function<IdentifiedLayer, IdentifiedLayer> removing() {
		int gate = ModOwners.ofCaller();
		return before -> choose(gate, nothing(before), before);
	}

	private static IdentifiedLayer nothing(IdentifiedLayer layer) {
		return IdentifiedLayer.of(layer.id(), (graphics, tick) -> {
		});
	}

	private static IdentifiedLayer choose(int gate, IdentifiedLayer on, IdentifiedLayer off) {
		if (gate < 0) return on;
		return IdentifiedLayer.of(on.id(), (graphics, tick) -> (Gates.on(gate) ? on : off).render(graphics, tick));
	}
}
*///?}
