package glitchcore.event;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** GlitchCore's events, as far as LiveMods reads them. */
public final class EventManager {
	private static final List<Consumer<Object>> LISTENERS = new ArrayList<>();

	private EventManager() {
	}

	public static void addListener(Consumer<Object> listener) {
		LISTENERS.add(listener);
	}

	public static void fire(Object event) {
		for (Consumer<Object> listener : LISTENERS) {
			listener.accept(event);
		}
	}
}
