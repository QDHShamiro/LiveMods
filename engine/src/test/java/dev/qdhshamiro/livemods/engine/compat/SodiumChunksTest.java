package dev.qdhshamiro.livemods.engine.compat;

import static net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTracker.place;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;

import net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTracker;
import net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTrackerHolder;

import org.junit.jupiter.api.Test;

class SodiumChunksTest {
	@Test
	void learnsWhatCameAndWentMeanwhile() throws ReflectiveOperationException {
		ChunkTracker tracker = new ChunkTracker();
		tracker.onChunkStatusAdded(-3, 5, 3);
		tracker.onChunkStatusAdded(4, -4, 1);
		ChunkTrackerHolder level = () -> tracker;
		SodiumChunks.recount(level, new long[] {place(4, -4), place(-60, -61)});
		assertEquals(Set.of(place(4, -4), place(-60, -61)), tracker.places());
	}

	@Test
	void worldWithoutSodiumStaysAsItIs() {
		assertDoesNotThrow(() -> SodiumChunks.recount("a world", new long[] {place(1, 2)}));
	}
}
