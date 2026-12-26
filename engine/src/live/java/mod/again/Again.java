package mod.again;

import mod.g.ModG;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

/** Comes in two versions. Each one signs a title of the game and hooks into an event of another mod. */
public class Again implements ModInitializer {
	public static String version;

	@Override
	public void onInitialize() {
		version = FabricLoader.getInstance().getModContainer("mod-again").orElseThrow().getMetadata().getVersion().getFriendlyString();
		String mine = "again " + version;
		ModG.EVENT.register(log -> log.add(mine));
	}
}
