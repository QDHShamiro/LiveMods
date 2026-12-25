package dev.qdhshamiro.livemods.engine.event;

import java.util.BitSet;

/** What every event of Fabric API can do while LiveMods is there. */
public interface SwitchableEvent {
	/** Leaves out the listeners of switched off mods from now on, if one of these switches matters here. */
	void livemods$refresh(BitSet gates);

	/** @return whether one of these mods listens */
	boolean livemods$concerns(BitSet gates);

	/** @return an invoker for the listeners of these mods only, even if they are off */
	Object livemods$only(BitSet gates);
}
