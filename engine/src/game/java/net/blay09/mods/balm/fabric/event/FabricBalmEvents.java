package net.blay09.mods.balm.fabric.event;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import mini.game.Listener;

/** Balm's events up to 21.10, as far as LiveMods reads them. */
public class FabricBalmEvents {
	private final Map<Class<?>, List<Consumer<?>>> eventHandlers = new HashMap<>();
	private final List<Listener> ticks = new ArrayList<>();

	public <T> void onEvent(Class<T> event, Consumer<T> handler) {
		eventHandlers.computeIfAbsent(event, any -> new ArrayList<>()).add(handler);
	}

	public <T> void fireEvent(T event) {
		eventHandlers.getOrDefault(event.getClass(), List.of()).forEach(handler -> fireEventHandler(handler, event));
	}

	@SuppressWarnings("unchecked")
	private <T> void fireEventHandler(Consumer<T> handler, Object event) {
		handler.accept((T) event);
	}

	public <T> void onTickEvent(String type, String phase, T handler) {
		ticks.add((Listener) handler);
	}

	public void tick(List<String> log) {
		ticks.forEach(handler -> handler.hear(log));
	}
}
