package dev.qdhshamiro.livemods.engine.event;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/**
 * Leaves the listeners of switched off mods out when Fabric API builds the invoker of an event. The list of the event
 * itself stays complete, so everybody is back in the old order afterwards.
 */
public final class EventSwitch {
	/** Events of other libraries. Those of Fabric API are already in a list of their own. */
	private static final Set<SwitchableEvent> TRACKED = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

	private EventSwitch() {
	}

	/** Called by Fabric API whenever it builds an invoker. */
	public static Object[] active(Object[] listeners) {
		if (allOn(listeners)) return listeners;
		return Arrays.stream(listeners).filter(ModOwners::isOn).toArray(size -> Arrays.copyOf(listeners, size));
	}

	/** The same for an event that new mods have brought. They count on it at their own start, and nobody else knows it yet. */
	public static Object[] activeOrStarting(Object[] listeners) {
		return Arrays.stream(listeners).filter(ModOwners::isOnOrStarting).toArray(size -> Arrays.copyOf(listeners, size));
	}

	/** The same for a library that keeps its listeners in a list. */
	public static ArrayList<?> active(ArrayList<?> listeners) {
		Object[] plain = unwrap(listeners);
		if (allOn(plain)) return listeners;
		ArrayList<Object> active = new ArrayList<>();
		for (int i = 0; i < plain.length; i++) {
			if (ModOwners.isOn(plain[i])) active.add(listeners.get(i));
		}
		return active;
	}

	/** Architectury puts a listener and its priority into a record since Minecraft 26. */
	public static Object[] unwrap(List<?> listeners) {
		return listeners.stream().map(listener -> {
			if (!(listener instanceof Record pair)) return listener;
			try {
				Method inner = pair.getClass().getDeclaredMethod("listener");
				inner.setAccessible(true);
				return inner.invoke(pair);
			} catch (ReflectiveOperationException aRecordOfTheMod) {
				return listener;
			}
		}).toArray();
	}

	public static void track(Object event) {
		TRACKED.add((SwitchableEvent) event);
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

	/** Makes a change of these switches visible in all events. */
	public static void refresh(BitSet gates) throws ReflectiveOperationException {
		List<SwitchableEvent> tracked;
		synchronized (TRACKED) {
			tracked = List.copyOf(TRACKED);
		}
		tracked.forEach(event -> event.livemods$refresh(gates));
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
