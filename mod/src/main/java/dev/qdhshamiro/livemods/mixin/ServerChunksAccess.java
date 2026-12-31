package dev.qdhshamiro.livemods.mixin;

import net.minecraft.server.level.ServerChunkCache;
//? if >=1.21.5 {
import net.minecraft.world.level.TicketStorage;
//?} else {
/*import net.minecraft.server.level.DistanceManager;
*///?}

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerChunkCache.class)
public interface ServerChunksAccess {
	//? if >=1.21.5 {
	@Accessor("ticketStorage")
	TicketStorage livemods$tickets();
	//?} else {
	/*@Accessor("distanceManager")
	DistanceManager livemods$tickets();
	*///?}
}
