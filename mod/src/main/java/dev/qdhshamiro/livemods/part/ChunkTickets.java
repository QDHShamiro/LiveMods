package dev.qdhshamiro.livemods.part;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
//? if >=1.21.5 {
import net.minecraft.world.level.TicketStorage;
//?} else {
/*import net.minecraft.server.level.DistanceManager;
*///?}

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.mixin.ServerChunksAccess;
import dev.qdhshamiro.livemods.mixin.TicketsAccess;

/**
 * Mods like Lithium keep their own list of the tickets that run out, and only look there for old ones. Tickets from before
 * would stay for ever, and a world only closes when all of them are gone. So they come in once more.
 */
public final class ChunkTickets implements SwitchBoard.Part {
	private record Place(long chunk, Ticket/*? if <1.21.5 {*//*<?>*//*?}*/ ticket) {
	}

	@Override
	public String name() {
		return "tickets";
	}

	@Override
	public void after(BitSet gates, boolean on) {
		IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
		//? if >=1.21.5 {
		Class<?> keeper = TicketStorage.class;
		//?} else {
		/*Class<?> keeper = DistanceManager.class;
		*///?}
		if (!on || server == null || SectionCounts.changing(keeper, gates).isEmpty()) return;
		server.execute(() -> {
			for (ServerLevel level : server.getAllLevels()) again((TicketsAccess) ((ServerChunksAccess) level.getChunkSource()).livemods$tickets());
		});
	}

	private static void again(TicketsAccess tickets) {
		List<Place> old = new ArrayList<>();
		tickets.livemods$tickets().forEach((chunk, all) -> all.forEach(ticket -> {
			if (ticket.getType().timeout() > 0) old.add(new Place(chunk, ticket));
		}));
		for (Place place : old) {
			tickets.livemods$remove(place.chunk(), place.ticket());
			tickets.livemods$add(place.chunk(), place.ticket());
		}
	}
}
