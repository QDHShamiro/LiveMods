package mod.a;

import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import mini.game.Badge;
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

	public static Badge badge(Consumer<Badge> list) {
		return new Badge(list);
	}

	public static Runnable worker(Supplier<?> work) {
		return () -> work.get();
	}

	public static <T> T call(Supplier<T> work) {
		return work.get();
	}
}
