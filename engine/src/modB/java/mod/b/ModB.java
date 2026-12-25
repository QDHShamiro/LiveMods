package mod.b;

import java.util.function.Supplier;

import mini.game.Listener;

public final class ModB {
	private ModB() {
	}

	public static Listener listener(String name) {
		return log -> log.add(name);
	}

	public static <T> Supplier<T> helper(Supplier<T> work) {
		return () -> work.get();
	}
}
