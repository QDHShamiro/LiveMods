package dev.qdhshamiro.livemods.engine.event;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Set;

import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/**
 * Leaves the listeners of switched off mods out when Fabric API builds the invoker of an event. The list of the event
 * itself stays complete, so everybody is back in the old order afterwards.
 */
public final class EventSwitch {
	private EventSwitch() {
	}

	/** Called by Fabric API whenever it builds an invoker. */
	public static Object[] active(Object[] listeners) {
		if (allOn(listeners)) return listeners;
		return Arrays.stream(listeners).filter(ModOwners::isOn).toArray(size -> Arrays.copyOf(listeners, size));
	}

	public static boolean allOn(Object[] listeners) {
		for (Object listener : listeners) {
			if (!ModOwners.isOn(listener)) return false;
		}
		return true;
	}

	public static boolean concerns(Object[] listeners, BitSet gates) {
		for (Object listener : listeners) {
			if (ModOwners.isFrom(listener, gates)) return true;
		}
		return false;
	}

	/** The listeners of these mods and nobody else. */
	public static Object[] only(Object[] listeners, BitSet gates) {
		return Arrays.stream(listeners).filter(listener -> ModOwners.isFrom(listener, gates)).toArray(size -> Arrays.copyOf(listeners, size));
	}

	/** Makes a change of these switches visible in all events. Without Fabric API there is nothing to do. */
	public static void refresh(BitSet gates) throws ReflectiveOperationException {
		Field all;
		try {
			all = Class.forName("net.fabricmc.fabric.impl.base.event.EventFactoryImpl").getDeclaredField("ARRAY_BACKED_EVENTS");
		} catch (ClassNotFoundException noFabricApi) {
			return;
		}
		all.setAccessible(true);
		for (Object event : (Set<?>) all.get(null)) {
			if (!(event instanceof SwitchableEvent switchable)) {
				throw new NoSuchMethodException("the events of this Fabric API version have no switch");
			}
			switchable.livemods$refresh(gates);
		}
	}
}
