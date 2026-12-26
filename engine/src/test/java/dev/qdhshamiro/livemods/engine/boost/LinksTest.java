package dev.qdhshamiro.livemods.engine.boost;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.invoke.MethodHandleProxies;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;

class LinksTest {
	private static final int PLACES = 3_000;

	/** The world and the picture come to a new place at the same moment. */
	@Test
	@SuppressWarnings("unchecked")
	void manyThreadsMayAskFirst() throws Exception {
		int threads = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors()));
		List<Predicate<Object>> places = new ArrayList<>();
		for (int i = 0; i < PLACES; i++) places.add(MethodHandleProxies.asInterfaceInstance(Predicate.class, Links.isDuck(MethodHandles.lookup(), "is", MethodType.methodType(boolean.class, Object.class), "java/lang/Runnable").dynamicInvoker()));
		AtomicInteger arrived = new AtomicInteger();
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		try {
			List<Future<?>> done = new ArrayList<>();
			for (int i = 0; i < threads; i++) {
				done.add(pool.submit(() -> {
					for (int place = 0; place < PLACES; place++) {
						arrived.incrementAndGet();
						while (arrived.get() < threads * (place + 1)) Thread.onSpinWait();
						assertFalse(places.get(place).test("text"));
					}
				}));
			}
			for (Future<?> each : done) each.get(1, TimeUnit.MINUTES);
		} finally {
			pool.shutdownNow();
		}
	}
}
