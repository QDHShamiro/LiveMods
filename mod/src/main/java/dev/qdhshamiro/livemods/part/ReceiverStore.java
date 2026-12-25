package dev.qdhshamiro.livemods.part;

import java.util.Collection;
import java.util.Map;

import net.minecraft.resources.Identifier;

/** A place where Fabric API keeps who receives which packet: one for all connections, and one per connection. */
public interface ReceiverStore {
	Map<Identifier, Object> livemods$active();

	/** Receivers of mods that are off. */
	Map<Identifier, Object> livemods$parked();

	void livemods$add(Identifier channel, Object receiver);

	void livemods$remove(Identifier channel);

	Collection<ReceiverStore> livemods$connections();
}
