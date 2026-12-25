package mod.b;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import mini.game.Listener;

public final class ModB {
	private ModB() {
	}

	/** The same as a plain consumer, which is what most libraries want. */
	public static Consumer<Object> hearer(String name, List<String> log) {
		return event -> log.add(name);
	}

	public static Listener listener(String name) {
		return log -> log.add(name);
	}

	public static <T> Supplier<T> helper(Supplier<T> work) {
		return () -> work.get();
	}
}
