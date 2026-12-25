package mod.a;

import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import mini.game.Listener;

public final class ModA {
	private ModA() {
	}

	public static Listener listener(String name) {
		return log -> log.add(name);
	}

	public static <T> T hand(T thing, UnaryOperator<T> to) {
		return to.apply(thing);
	}

	public static Runnable worker(Supplier<?> work) {
		return () -> work.get();
	}

	public static <T> T call(Supplier<T> work) {
		return work.get();
	}
}
