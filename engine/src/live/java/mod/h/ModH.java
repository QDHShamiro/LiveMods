package mod.h;

import net.fabricmc.api.ModInitializer;

/** Fails when it starts, like a mod that wants to add blocks to a running game. */
public class ModH implements ModInitializer {
	@Override
	public void onInitialize() {
		throw new IllegalStateException("too late");
	}
}
