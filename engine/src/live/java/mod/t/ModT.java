package mod.t;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.api.ModInitializer;

import mini.game.Crown;
import mini.game.Depot;

/** Wants what its mixins have put into the start of the game, into a class of its own and into an interface of the game. */
public class ModT implements ModInitializer {
	public static final List<String> DISHES = new ArrayList<>();
	public static String seal;

	@Override
	public void onInitialize() {
		if (!Depot.TOOLS.contains("drill")) throw new IllegalStateException("the game has started without the drill");
		Depot.TOOLS.add(Platform.name());
		Depot.TOOLS.add(Crown.WORN.colour());
		DISHES.add("cake");
		seal = " wax ";
	}
}
