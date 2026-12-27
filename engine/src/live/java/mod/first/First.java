package mod.first;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.api.ModInitializer;

/** Needs what it has set up when the game started. */
public class First implements ModInitializer {
	public static final List<String> STEPS = new ArrayList<>();

	@Override
	public void onInitialize() {
		if (STEPS.isEmpty()) throw new IllegalStateException("nothing was set up");
		STEPS.add("main");
	}
}
