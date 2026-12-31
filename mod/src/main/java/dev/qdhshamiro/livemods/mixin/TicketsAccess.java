package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.5
import java.util.List;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
//? if <1.21.5
//import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.Ticket;
//? if >=1.21.5 {
import net.minecraft.world.level.TicketStorage;
//?} else {
/*import net.minecraft.util.SortedArraySet;
*///?}

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** What keeps the chunks of a world loaded. */
//? if >=1.21.5 {
@Mixin(TicketStorage.class)
public interface TicketsAccess {
	@Accessor("tickets")
	Long2ObjectOpenHashMap<List<Ticket>> livemods$tickets();

	@Invoker("addTicket")
	boolean livemods$add(long chunk, Ticket ticket);

	@Invoker("removeTicket")
	boolean livemods$remove(long chunk, Ticket ticket);
}
//?} else {
/*@Mixin(DistanceManager.class)
public interface TicketsAccess {
	@Accessor("tickets")
	Long2ObjectOpenHashMap<SortedArraySet<Ticket<?>>> livemods$tickets();

	@Invoker("addTicket")
	void livemods$add(long chunk, Ticket<?> ticket);

	@Invoker("removeTicket")
	void livemods$remove(long chunk, Ticket<?> ticket);
}
*///?}
