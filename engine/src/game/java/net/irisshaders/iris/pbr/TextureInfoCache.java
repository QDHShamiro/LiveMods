package net.irisshaders.iris.pbr;

import java.util.HashMap;
import java.util.Map;

public final class TextureInfoCache {
	public static final TextureInfoCache INSTANCE = new TextureInfoCache();

	private final Map<Integer, String> cache = new HashMap<>();

	private TextureInfoCache() {
	}

	public String getInfo(int id) {
		return cache.computeIfAbsent(id, key -> "picture " + key);
	}

	public int size() {
		return cache.size();
	}
}
