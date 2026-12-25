package dev.qdhshamiro.livemods.gametest;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.server.level.ServerPlayer;

import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.probe.Probe;

/** Switches the probe with the command, like a player, and looks at every part of the game it uses. */
final class ProbeChecks {
	private record Seen(boolean ticks, boolean hud, boolean key, boolean command, boolean announced, boolean packet) {
		static Seen all(boolean on) {
			return new Seen(on, on, on, on, on, on);
		}
	}

	private ProbeChecks() {
	}

	static void run(ClientGameTestContext context, TestSingleplayerContext world) {
		equal("joins", 1, Probe.joins);
		equal("at the start", Seen.all(true), look(context, world));
		command(context, "livemods off " + Probe.ID);
		equal("switch", false, Gates.isOn(Probe.ID));
		equal("leaves", 1, Probe.leaves);
		equal("switched off", Seen.all(false), look(context, world));
		command(context, "livemods on " + Probe.ID);
		equal("switch", true, Gates.isOn(Probe.ID));
		equal("joins again", 2, Probe.joins);
		equal("switched on again", Seen.all(true), look(context, world));
	}

	private static void command(ClientGameTestContext context, String command) {
		context.runOnClient(client -> client.getConnection().sendCommand(command));
		context.waitTicks(3);
	}

	private static Seen look(ClientGameTestContext context, TestSingleplayerContext world) {
		int ticks = Probe.ticks;
		int frames = Probe.frames;
		int packets = Probe.packets;
		context.getInput().pressKey(Probe.KEY);
		boolean announced = world.getServer().computeOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerPlayNetworking.send(player, new Probe.Ping());
			return ServerPlayNetworking.canSend(player, Probe.Ping.TYPE);
		});
		context.waitTicks(5);
		boolean key = context.computeOnClient(client -> Probe.KEY.consumeClick());
		boolean command = ClientCommandManager.getActiveDispatcher().getRoot().getChild(Probe.COMMAND) != null;
		return new Seen(Probe.ticks > ticks, Probe.frames > frames, key, command, announced, Probe.packets > packets);
	}

	private static void equal(String what, Object expected, Object actual) {
		if (!expected.equals(actual)) throw new AssertionError(what + ": expected " + expected + " but was " + actual);
	}
}
