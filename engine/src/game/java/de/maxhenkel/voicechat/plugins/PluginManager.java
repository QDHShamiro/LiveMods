package de.maxhenkel.voicechat.plugins;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The dispatch of Simple Voice Chat, as far as LiveMods reads it. */
public class PluginManager {
	private final List<Consumer<Object>> events = new ArrayList<>();
	private final List<Consumer<Object>> audioListeners = new ArrayList<>();

	public void register(Consumer<Object> event, Consumer<Object> audioListener) {
		events.add(event);
		audioListeners.add(audioListener);
	}

	public void dispatchEvent(Object event) {
		for (Consumer<Object> listener : events) {
			listener.accept(event);
		}
	}

	public void onListenerAudio(Object packet) {
		for (Consumer<Object> listener : audioListeners) {
			listener.accept(packet);
		}
	}
}
