package fuzs.puzzleslib.fabric.api.event.v1;

import dev.architectury.event.Event;
import dev.architectury.event.EventFactory;

/** Has the name of the one in Puzzles Lib, so that the real file finds it. */
public final class FabricLifecycleEvents {
	public static final Event<Runnable> LOAD_COMPLETE = EventFactory.of(listeners -> () -> listeners.forEach(Runnable::run));

	private FabricLifecycleEvents() {
	}
}
