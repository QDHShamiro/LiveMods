package net.irisshaders.iris.pbr.texture;

import net.irisshaders.iris.Iris;

public final class PBRTextureManager {
	public static final PBRTextureManager INSTANCE = new PBRTextureManager();

	private PBRTextureManager() {
	}

	public void clear() {
		Iris.DONE.add("clear");
	}
}
