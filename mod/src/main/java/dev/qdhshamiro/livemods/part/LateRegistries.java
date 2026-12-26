package dev.qdhshamiro.livemods.part;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.Registry;
//? if >=1.19.3
import net.minecraft.core.registries.BuiltInRegistries;
//? if >=1.20
import net.minecraft.world.item.CreativeModeTabs;

import dev.qdhshamiro.livemods.engine.load.LiveLoader;
//? if >=1.20
import dev.qdhshamiro.livemods.mixin.CreativeTabsAccess;

/** The game takes blocks, items and the like only while it starts. For mods that join later its lists open once more. */
public final class LateRegistries {
	private static final int LONGEST_WAIT = 10;
	private static final Set<Closable> OPEN = new LinkedHashSet<>();
	private static CountDownLatch done = new CountDownLatch(0);

	/** Such a list. */
	public interface Closable {
		boolean livemods$isOpen();

		void livemods$close();
	}

	private LateRegistries() {
	}

	/** @return whether a mod that joins right now may write to the list */
	public static boolean open(Closable registry) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || !LiveLoader.isStarting() || !client.isSameThread()) return false;
		if (OPEN.isEmpty()) {
			holdWorld(client.getSingleplayerServer());
			LiveLoader.afterStart(LateRegistries::close);
		}
		OPEN.add(registry);
		return true;
	}

	/** The world runs in its own thread and must not read a list while it changes. */
	private static void holdWorld(IntegratedServer world) {
		if (world == null) return;
		CountDownLatch held = new CountDownLatch(1);
		CountDownLatch end = new CountDownLatch(1);
		done = end;
		world.execute(() -> {
			held.countDown();
			await(end);
		});
		await(held);
	}

	private static void await(CountDownLatch latch) {
		try {
			latch.await(LONGEST_WAIT, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static void close() {
		try {
			// a mod may have brought its own list
			for (Object each : all()) {
				if (each instanceof Closable registry && registry.livemods$isOpen()) OPEN.add(registry);
			}
			OPEN.forEach(Closable::livemods$close);
			//? if >=26.1
			//giveComponents(Minecraft.getInstance());
			//? if >=1.20 {
			CreativeModeTabs.validate();
			CreativeTabsAccess.livemods$forget(null);
			//?}
		} finally {
			OPEN.clear();
			done.countDown();
		}
	}

	static Iterable<? extends Registry<?>> all() {
		//? if >=1.19.3
		return BuiltInRegistries.REGISTRY;
		//? else
		//return Registry.REGISTRY;
	}
	//? if >=26.1 {

	/*// what an item is made of is only known since the world was loaded
	private static void giveComponents(Minecraft client) {
		if (client.level == null) return;
		BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(client.level.registryAccess()).forEach(each -> each.apply());
	}
	*///?}
}
