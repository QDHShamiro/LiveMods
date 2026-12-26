package dev.qdhshamiro.livemods.part;

import java.util.BitSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.load.LiveLoader;

/** The world runs in its own thread. It stands still between two ticks while the game changes something that both work with. */
public final class HeldWorld implements SwitchBoard.Part {
	/** After so many seconds the world goes on by itself. */
	static final int LONGEST = 10;
	private static CountDownLatch end = new CountDownLatch(0);
	/** There the world would only stand still after the turn of the game. */
	private static boolean takesTurns;

	@Override
	public String name() {
		return "world";
	}

	@Override
	public void joining() {
		Minecraft client = Minecraft.getInstance();
		MinecraftServer world = client == null ? null : client.getSingleplayerServer();
		if (world != null) WorldCopy.make(world);
	}

	/** What mods write into at their start nobody guards, usually there is no world yet. */
	@Override
	public void starting(BitSet gates) {
		Minecraft client = Minecraft.getInstance();
		if (client == null) return;
		hold(client, LONGEST);
		LiveLoader.afterStart(HeldWorld::letGo);
	}

	/** In some tests the world never runs at the same time as the game. */
	public static void takeTurns() {
		takesTurns = true;
	}

	/** @param seconds how long the game waits for a world that is busy */
	static void hold(Minecraft client, int seconds) {
		letGo();
		MinecraftServer world = client.getSingleplayerServer();
		if (world == null || takesTurns) return;
		CountDownLatch still = new CountDownLatch(1);
		CountDownLatch again = new CountDownLatch(1);
		end = again;
		world.execute(() -> {
			still.countDown();
			await(again, LONGEST);
		});
		await(still, seconds);
	}

	static void letGo() {
		end.countDown();
	}

	private static void await(CountDownLatch latch, int seconds) {
		try {
			latch.await(seconds, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
