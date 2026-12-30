package mod.q;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.impl.renderer.RendererManager;

/** Draws the blocks of the game. */
public final class Painter implements ModInitializer {
	@Override
	public void onInitialize() {
		RendererManager.registerRenderer("painter");
	}
}
