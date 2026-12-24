package dev.qdhshamiro.livemods.engine.event;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Set;

import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/**
 * Leaves the listeners of switched off mods out when Fabric API builds the invoker of an event. The list of the event
 * itself stays complete, so everybody is back in the old order afterwards.
 */
public final class EventSwitch {
	private static final WeakIdentityMap BY_CALLER = new WeakIdentityMap();

	private EventSwitch() {
	}

	/** Called by Fabric API for each new listener. */
	public static Object registering(Object listener) {
		if (listener != null && ModOwners.of(listener.getClass()) == ModOwners.UNKNOWN) {
			int gate = ModOwners.ofCaller();
			if (gate >= 0) BY_CALLER.put(listener, gate);
		}
		return listener;
	}

	/** Called by Fabric API whenever it builds an invoker. */
	public static Object[] active(Object[] listeners) {
		if (allOn(listeners)) return listeners;
		return Arrays.stream(listeners).filter(EventSwitch::isOn).toArray(size -> Arrays.copyOf(listeners, size));
	}

	public static boolean allOn(Object[] listeners) {
		for (Object listener : listeners) {
			if (!isOn(listener)) return false;
		}
		return true;
	}

	public static boolean concerns(Object[] listeners, BitSet gates) {
		for (Object listener : listeners) {
			int gate = gateOf(listener);
			if (gate >= 0 && gates.get(gate)) return true;
		}
		return false;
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

	private static boolean isOn(Object listener) {
		int gate = gateOf(listener);
		return gate < 0 || Gates.on(gate);
	}

	private static int gateOf(Object listener) {
		int gate = ModOwners.of(listener.getClass());
		return gate == ModOwners.UNKNOWN ? BY_CALLER.get(listener, gate) : gate;
	}
}
