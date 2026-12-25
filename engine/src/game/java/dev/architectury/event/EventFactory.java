package dev.architectury.event;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Stands in for Architectury API, with the same names inside. */
public final class EventFactory {
	private EventFactory() {
	}

	public static <T> Event<T> of(Function<List<T>, T> function) {
		return new EventImpl<>(function);
	}

	private static class EventImpl<T> implements Event<T> {
		private final Function<List<T>, T> function;
		private T invoker;
		private final ArrayList<T> listeners = new ArrayList<>();

		EventImpl(Function<List<T>, T> function) {
			this.function = function;
		}

		@Override
		public T invoker() {
			if (invoker == null) update();
			return invoker;
		}

		@Override
		public void register(T listener) {
			listeners.add(listener);
			invoker = null;
		}

		public void update() {
			if (listeners.size() == 1) invoker = listeners.get(0);
			else invoker = function.apply(listeners);
		}
	}
}
