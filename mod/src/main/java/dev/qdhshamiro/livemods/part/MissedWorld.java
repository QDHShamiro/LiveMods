package dev.qdhshamiro.livemods.part;

import java.util.BitSet;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Everything around the player was loaded before the new mods came. */
public final class MissedWorld extends LatePart {
	/** The game keeps a few more chunks than it shows. */
	private static final int MORE = 3;

	@Override
	public String name() {
		return "world";
	}

	@Override
	void tell(Minecraft client, BitSet mods) {
		ClientLevel level = client.level;
		if (level == null || client.player == null) return;
		if (Listeners.any(ClientChunkEvents.CHUNK_LOAD, mods) || Listeners.any(ClientBlockEntityEvents.BLOCK_ENTITY_LOAD, mods)) {
			ChunkPos middle = client.player.chunkPosition();
			int distance = client.options.getEffectiveRenderDistance() + MORE;
			ChunkPos.rangeClosed(middle, distance).forEach(place -> {
				LevelChunk chunk = level.getChunkSource().getChunk(place.x, place.z, ChunkStatus.FULL, false);
				if (chunk != null) tell(level, chunk, mods);
			});
		}
		if (!Listeners.any(ClientEntityEvents.ENTITY_LOAD, mods)) return;
		for (Entity entity : level.entitiesForRendering()) Listeners.of(ClientEntityEvents.ENTITY_LOAD, mods).onLoad(entity, level);
	}

	private static void tell(ClientLevel level, LevelChunk chunk, BitSet mods) {
		Listeners.of(ClientChunkEvents.CHUNK_LOAD, mods).onChunkLoad(level, chunk);
		for (BlockEntity block : chunk.getBlockEntities().values()) Listeners.of(ClientBlockEntityEvents.BLOCK_ENTITY_LOAD, mods).onLoad(block, level);
	}
}
