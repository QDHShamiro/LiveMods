package dev.qdhshamiro.livemods.part;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import it.unimi.dsi.fastutil.objects.Reference2ReferenceMap;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceCollection;

/**
 * What a world remembers about the colors of its blocks. It takes a new kind of color as soon as somebody asks for it.
 * Several threads that build chunks ask at once.
 */
public final class LateColors<K, V> extends Reference2ReferenceOpenHashMap<K, V> {
	private final transient Map<K, V> late = new ConcurrentHashMap<>();
	private final transient Function<K, V> maker;

	private LateColors(Reference2ReferenceMap<K, V> known, Function<K, V> maker) {
		super(known);
		this.maker = maker;
	}

	public static <K, V> Reference2ReferenceMap<K, V> of(Reference2ReferenceMap<K, V> known, Function<?, ?> maker) {
		@SuppressWarnings("unchecked")
		Function<K, V> same = (Function<K, V>) maker;
		return new LateColors<>(known, same);
	}

	@Override
	@SuppressWarnings("unchecked")
	public V get(Object color) {
		V found = super.get(color);
		return found != null || color == null ? found : late.computeIfAbsent((K) color, maker);
	}

	/** The world goes through these when a chunk changes. */
	@Override
	public ReferenceCollection<V> values() {
		if (late.isEmpty()) return super.values();
		ReferenceArrayList<V> all = new ReferenceArrayList<>(super.values());
		all.addAll(late.values());
		return all;
	}
}
