package dev.qdhshamiro.livemods.engine.util;

import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Remembers something about an object without keeping the object alive and without calling its equals or hashCode. */
public final class WeakIdentityMap<V> {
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

	private final Map<Key, V> values = new ConcurrentHashMap<>();
	private final ReferenceQueue<Object> dead = new ReferenceQueue<>();

	public void put(Object object, V value) {
		removeDead();
		values.put(new Key(object, dead), value);
	}

	/** @return what is known about it already, or null if it is this value now */
	public V putIfAbsent(Object object, V value) {
		removeDead();
		return values.putIfAbsent(new Key(object, dead), value);
	}

	private void removeDead() {
		for (Reference<?> gone = dead.poll(); gone != null; gone = dead.poll()) values.remove(gone);
	}

	/** @return null if nothing is known about it */
	public V get(Object object) {
		return values.get(new Key(object, null));
	}

	public int size() {
		return values.size();
	}
}
