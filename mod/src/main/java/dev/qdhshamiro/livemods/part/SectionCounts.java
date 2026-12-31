package dev.qdhshamiro.livemods.part;

import java.util.BitSet;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;

/**
 * Mods like Lithium count more in each part of a chunk than the game does. While such a mod is not there or off, nobody
 * counts for it, so the game has to count again before the next one works with that part of the chunk.
 */
public final class SectionCounts implements SwitchBoard.Part {
	/**
	 * @param round   changes when a mod came back that counts
	 * @param waiting switches of mods that count and are off
	 */
	private record State(int round, int[] waiting) {
		/** Another one as soon as a mod is on, even before anybody hears of it. */
		int stamp() {
			int stamp = round;
			for (int gate : waiting) {
				if (Gates.isOpen(gate)) stamp++;
			}
			return stamp;
		}
	}

	private static volatile State state = new State(0, new int[0]);

	/** @return what a part of a chunk has to remember when it gets counted */
	public static int stamp() {
		return state.stamp();
	}

	@Override
	public String name() {
		return "counts";
	}

	@Override
	public void joined(BitSet gates) {
		waitFor(gates);
	}

	@Override
	public void after(BitSet gates, boolean on) {
		if (!on) {
			waitFor(gates);
			return;
		}
		BitSet back = counting(gates);
		if (back.isEmpty()) return;
		BitSet waiting = waiting();
		waiting.andNot(back);
		state = new State(state.round() + back.cardinality(), waiting.stream().toArray());
		countLoaded();
	}

	private static void waitFor(BitSet gates) {
		BitSet waiting = waiting();
		waiting.or(counting(gates));
		state = new State(state.round(), waiting.stream().toArray());
	}

	private static BitSet waiting() {
		BitSet waiting = new BitSet();
		for (int gate : state.waiting()) waiting.set(gate);
		return waiting;
	}

	private static BitSet counting(BitSet gates) {
		return changing(LevelChunkSection.class, gates);
	}

	/** @return those of the mods that have hooks in this class */
	static BitSet changing(Class<?> type, BitSet gates) {
		BitSet changing = new BitSet();
		gates.stream().filter(gate -> HookRegistry.of(Gates.nameOf(gate)).stream().anyMatch(hook -> hook.target().equals(type.getName()))).forEach(changing::set);
		return changing;
	}

	/** Mods also ask for the numbers where nothing changes. */
	private static void countLoaded() {
		Minecraft client = Minecraft.getInstance();
		if (client.level != null && client.player != null) count(client.level.getChunkSource(), client.player, client.options.getEffectiveRenderDistance());
		IntegratedServer server = client.getSingleplayerServer();
		if (server == null) return;
		server.execute(() -> {
			for (ServerLevel level : server.getAllLevels()) {
				for (Player player : level.players()) count(level.getChunkSource(), player, server.getPlayerList().getViewDistance());
			}
		});
	}

	private static void count(ChunkSource chunks, Player player, int distance) {
		int middleX = player.getBlockX() >> 4;
		int middleZ = player.getBlockZ() >> 4;
		for (int x = middleX - distance - 1; x <= middleX + distance + 1; x++) {
			for (int z = middleZ - distance - 1; z <= middleZ + distance + 1; z++) {
				LevelChunk chunk = chunks.getChunkNow(x, z);
				if (chunk == null) continue;
				for (LevelChunkSection section : chunk.getSections()) section.isRandomlyTicking(); // counts if it has to
			}
		}
	}
}
