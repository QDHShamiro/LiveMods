package mod.t;

import net.fabricmc.api.ModInitializer;

import mini.game.Depot;

/** Wants what its mixins have put into the start of the game and into a class of its own. */
public class ModT implements ModInitializer {
	@Override
	public void onInitialize() {
		if (!Depot.TOOLS.contains("drill")) throw new IllegalStateException("the game has started without the drill");
		Depot.TOOLS.add(Platform.name());
	}
}
