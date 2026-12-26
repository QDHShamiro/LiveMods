package net.caffeinemc.mods.sodium.client.render.chunk.map;

/** Stands in for the one of Sodium. */
public interface ChunkTrackerHolder {
	static ChunkTracker get(Object level) {
		return ((ChunkTrackerHolder) level).sodium$getTracker();
	}

	ChunkTracker sodium$getTracker();
}
