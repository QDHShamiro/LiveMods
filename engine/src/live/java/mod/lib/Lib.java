package mod.lib;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

/** A library that comes in several versions. */
public class Lib implements ModInitializer {
	public static String version;

	@Override
	public void onInitialize() {
		version = FabricLoader.getInstance().getModContainer("mod-lib").orElseThrow().getMetadata().getVersion().getFriendlyString();
	}
}
