package dev.qdhshamiro.livemods.engine.event;

import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Remembers a number for an object without keeping the object alive and without calling its equals or hashCode. */
final class WeakIdentityMap {
	private static final class Key extends WeakReference<Object> {
		private final int hash;

		Key(Object object, ReferenceQueue<Object> queue) {
			super(object, queue);
			hash = System.identityHashCode(object);
		}

		@Override
		public int hashCode() {
			return hash;
		}

		@Override
		public boolean equals(Object other) {
			if (this == other) return true;
			Object object = get();
			return object != null && other instanceof Key key && key.get() == object;
		}
	}

	private final Map<Key, Integer> values = new ConcurrentHashMap<>();
	private final ReferenceQueue<Object> dead = new ReferenceQueue<>();

	void put(Object object, int value) {
		for (Reference<?> gone = dead.poll(); gone != null; gone = dead.poll()) values.remove(gone);
		values.put(new Key(object, dead), value);
	}

	int get(Object object, int fallback) {
		return values.getOrDefault(new Key(object, null), fallback);
	}

	int size() {
		return values.size();
	}
}
