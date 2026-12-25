package mod.g;

import java.util.ArrayList;
import java.util.List;

import mini.game.Attic;
import mini.game.Listener;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

/** Only touches a class that nobody has used yet, so it does not need Boost. */
public class ModG implements ModInitializer {
	public static final Event<Listener> EVENT = EventFactory.createArrayBacked(Listener.class, listeners -> log -> {
		for (Listener listener : listeners) listener.hear(log);
	});
	/** What the attic says while the mod starts. */
	public static String atStart;

	@Override
	public void onInitialize() {
		atStart = new Attic().describe();
		EVENT.register(log -> log.add("g"));
	}

	public static List<String> heard() {
		List<String> log = new ArrayList<>();
		EVENT.invoker().hear(log);
		return log;
	}

	public static String peek(Attic attic) {
		return attic.dust(attic.boxes);
	}
}
