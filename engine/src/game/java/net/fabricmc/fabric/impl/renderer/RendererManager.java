package net.fabricmc.fabric.impl.renderer;

/** Looks like the one in Fabric API. */
public final class RendererManager {
	private static Object activeRenderer;

	private RendererManager() {
	}

	public static Object getRenderer() {
		return activeRenderer;
	}

	public static void registerRenderer(Object renderer) {
		if (activeRenderer != null) throw new UnsupportedOperationException("Attempted to register a second rendering plug-in.");
		activeRenderer = renderer;
	}
}
