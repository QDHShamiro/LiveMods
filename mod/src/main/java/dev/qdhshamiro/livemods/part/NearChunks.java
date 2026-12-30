package dev.qdhshamiro.livemods.part;

import java.util.Objects;
import java.util.stream.Stream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** The chunks the game has in memory right now, also those that are too far away to be shown. */
final class NearChunks {
	/** A server sends no more, whatever the player has set. */
	private static final int FURTHEST = 32;
	/** The game keeps a few more chunks than the server says. */
	private static final int MORE = 3;

	private NearChunks() {
	}

	static Stream<LevelChunk> of(Minecraft client) {
		ClientLevel level = client.level;
		if (level == null || client.player == null) return Stream.empty();
		int distance = Math.max(client.options.getEffectiveRenderDistance(), FURTHEST) + MORE;
		return ChunkPos.rangeClosed(client.player.chunkPosition(), distance)
				.map(place -> level.getChunkSource().getChunk(place.x, place.z, ChunkStatus.FULL, false))
				.filter(Objects::nonNull);
	}
}
