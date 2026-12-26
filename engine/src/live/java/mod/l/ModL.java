package mod.l;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

/** A library that starts the mods that use it, once, when it starts itself. */
public class ModL implements ModInitializer {
	@Override
	public void onInitialize() {
		FabricLoader.getInstance().invokeEntrypoints("mod-l", Guest.class, Guest::arrive);
	}
}
