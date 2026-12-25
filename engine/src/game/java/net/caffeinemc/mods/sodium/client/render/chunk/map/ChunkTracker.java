package net.caffeinemc.mods.sodium.client.render.chunk.map;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Keeps its list like the one of Sodium. */
public final class ChunkTracker {
	private final Map<Long, Integer> chunkStatus = new HashMap<>();

	public void onChunkStatusAdded(int x, int z, int flags) {
		chunkStatus.merge(place(x, z), flags, (a, b) -> a | b);
	}

	public void onChunkStatusRemoved(int x, int z, int flags) {
		chunkStatus.computeIfPresent(place(x, z), (place, had) -> (had & ~flags) == 0 ? null : had & ~flags);
	}

	public Set<Long> places() {
		return chunkStatus.keySet();
	}

	public static long place(int x, int z) {
		return x & 0xFFFFFFFFL | (long) z << 32;
	}
}
