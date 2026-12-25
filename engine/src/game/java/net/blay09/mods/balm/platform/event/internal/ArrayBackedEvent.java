package net.blay09.mods.balm.platform.event.internal;

import java.util.Arrays;
import java.util.Objects;
import java.util.function.Function;

/** Balm's events since 21.11, as far as LiveMods reads them. */
public final class ArrayBackedEvent<T> {
	private final Function<T[], T> invokerFactory;
	private final Object lock = new Object();
	private T[] handlers;
	private T invoker;

	public ArrayBackedEvent(T[] none, Function<T[], T> invokerFactory) {
		this.invokerFactory = invokerFactory;
		this.handlers = none;
		update();
	}

	void update() {
		invoker = invokerFactory.apply(handlers);
	}

	public void register(Object phase, T listener) {
		Objects.requireNonNull(phase, "phase");
		Objects.requireNonNull(listener, "listener");
		synchronized (lock) {
			handlers = Arrays.copyOf(handlers, handlers.length + 1);
			handlers[handlers.length - 1] = listener;
			update();
		}
	}

	public T invoker() {
		return invoker;
	}
}
