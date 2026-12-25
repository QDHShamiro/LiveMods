package dev.qdhshamiro.livemods.engine.owner;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.Test;

import mini.game.Game;
import mod.a.ModA;

class OwnThreadsTest {
	private final CountDownLatch there = new CountDownLatch(1);
	private final CountDownLatch end = new CountDownLatch(1);

	private String work() {
		there.countDown();
		try {
			end.await();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		return "";
	}

	private Map<String, List<String>> during(Runnable work) throws InterruptedException {
		Thread thread = new Thread(work, "for the test");
		thread.start();
		there.await();
		try {
			return OwnThreads.of(List.of("mod-a", "mod-b"));
		} finally {
			end.countDown();
			thread.join();
		}
	}

	@Test
	void aThreadBelongsToTheModThatRunsIt() throws InterruptedException {
		assertEquals(Map.of("mod-a", List.of("for the test")), during(ModA.worker(this::work)));
		assertEquals(Map.of(), OwnThreads.of(List.of("mod-a", "mod-b")));
	}

	@Test
	void theGameInsideOfAModIsNoThreadOfTheMod() throws InterruptedException {
		assertEquals(Map.of(), during(() -> new Game().ask(() -> ModA.call(this::work))));
	}
}
