package dev.qdhshamiro.livemods.part;

import java.util.BitSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.SimpleReloadInstance;
import net.minecraft.util.Unit;
import net.minecraft.util.Util;

import org.slf4j.Logger;

import dev.qdhshamiro.livemods.mixin.ResourceManagerAccess;

/**
 * New mods read their files before their hooks see an open world, as they do when the game starts. If the game has to load
 * everything again for them, that comes on top, because the world goes on until it is done.
 */
public final class FirstReading extends LatePart {
	private static final Logger LOG = LogUtils.getLogger();
	private static final long LONGEST_WAIT = TimeUnit.SECONDS.toNanos(3);

	private List<PreparableReloadListener> listeners = List.of();
	/** Those the game has read. A hook can put more between them. New mods go on one after the other, and each only brings its own. */
	private List<PreparableReloadListener> known = List.of();
	private boolean needsAll;

	/** For the moment at which nobody waits any more, the game itself goes on with the work. */
	private static final class Turns implements Executor {
		private final BlockingQueue<Runnable> open = new LinkedBlockingQueue<>();
		private final Executor later;
		private boolean isOver;

		Turns(Executor later) {
			this.later = later;
		}

		@Override
		public synchronized void execute(Runnable work) {
			if (isOver) later.execute(work);
			else open.add(work);
		}

		/** A mod can wait for something that only comes when the game goes on, so there is an end to this. */
		void workUntil(CompletableFuture<?> done) {
			long start = System.nanoTime();
			try {
				while (!done.isDone() && System.nanoTime() - start < LONGEST_WAIT) {
					Runnable next = open.poll(5, TimeUnit.MILLISECONDS);
					if (next != null) next.run();
				}
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			close();
		}

		private synchronized void close() {
			isOver = true;
			open.forEach(later::execute);
			open.clear();
		}
	}

	/** @param all whether the game itself has to load again, too */
	void wants(List<PreparableReloadListener> listeners, boolean all) {
		this.listeners = listeners;
		known = List.copyOf(all());
		needsAll = all;
	}

	private static List<PreparableReloadListener> all() {
		return ((ResourceManagerAccess) Minecraft.getInstance().getResourceManager()).livemods$listeners();
	}

	/** Others can build on what a hook has added, so that comes first. */
	private List<PreparableReloadListener> added(BitSet mods) {
		List<PreparableReloadListener> all = List.copyOf(all());
		Set<PreparableReloadListener> added = new LinkedHashSet<>(all);
		known.forEach(added::remove);
		added.addAll(listeners);
		added.addAll(ResourcePart.takeAdded(mods));
		listeners = List.of();
		known = all;
		return List.copyOf(added);
	}

	@Override
	public String name() {
		return "files";
	}

	@Override
	void tell(Minecraft client, BitSet mods) {
		Runnable then = () -> MissedStart.tellTags(client, mods);
		CompletableFuture<?> reading = read(client, added(mods));
		if (needsAll || reading.isCompletedExceptionally()) {
			ResourcePart.load(client).thenRunAsync(then, client);
		} else if (!reading.isDone()) { // otherwise the mods hear it with the open world
			reading.thenRunAsync(then, client);
		}
	}

	/** @return fails if one of them needs what the game itself prepares while it loads */
	private static CompletableFuture<?> read(Minecraft client, List<PreparableReloadListener> listeners) {
		if (listeners.isEmpty()) return CompletableFuture.completedFuture(null);
		Turns turns = new Turns(client);
		CompletableFuture<?> done;
		try {
			done = SimpleReloadInstance.of(client.getResourceManager(), listeners, Util.backgroundExecutor(), turns, CompletableFuture.completedFuture(Unit.INSTANCE)).done();
		} catch (RuntimeException missing) {
			done = CompletableFuture.failedFuture(missing);
		}
		turns.workUntil(done);
		done.exceptionally(problem -> {
			LOG.info("New mods cannot read their files alone, everything loads again: {}", problem.toString());
			return null;
		});
		return done;
	}
}
