package dev.qdhshamiro.livemods.engine.event;

import java.util.BitSet;

/** What every event of Fabric API can do once the mixin is in. */
public interface SwitchableEvent {
	/** Builds the invoker again if one of these mods listens. */
	void livemods$refresh(BitSet gates);
}
