package dev.qdhshamiro.livemods.part;

import java.util.BitSet;

import net.fabricmc.fabric.api.event.Event;

import dev.qdhshamiro.livemods.engine.event.SwitchableEvent;

final class Listeners {
	private Listeners() {
	}

	/** Calls the listeners of these mods and nobody else. */
	@SuppressWarnings("unchecked")
	static <T> T of(Event<T> event, BitSet gates) {
		return (T) ((SwitchableEvent) event).livemods$only(gates);
	}

	static boolean any(Event<?> event, BitSet gates) {
		return ((SwitchableEvent) event).livemods$concerns(gates);
	}
}
