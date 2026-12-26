package dev.qdhshamiro.livemods.gametest;

import java.util.List;
import java.util.function.Consumer;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import net.minecraft.client.resources.language.I18n;

import dev.qdhshamiro.livemods.late.Late;

/** Whether the late mod got everything. A class of its own, because it can only be loaded once the mod is there. */
final class LateChecks {
	/** What happens once, no matter how often the mod is switched. */
	private record Once(int clientStarts, int serverStarts, int joins, int reads, boolean chunks, boolean entities, String keyName, boolean picture) {
	}

	private record Seen(boolean ticks, boolean mixin, boolean hud, boolean key, boolean command) {
		static Seen all(boolean on) {
			return new Seen(on, on, on, on, on);
		}
	}

	private LateChecks() {
	}

	static void run(ClientGameTestContext context) {
		equal("caught up", new Once(1, 1, 1, 1, true, true, "Late key", true), once(context));
		//? if >=1.21.6
		equal("those who draw into menus", 1, Late.renderers);
		equal("added", Seen.all(true), look(context));
		equal("things in the inventory", 3, take(context));
		int chunks = Late.chunks;
		AddingChecks.command(context, "livemods off " + Late.ID);
		equal("switched off", Seen.all(false), look(context));
		AddingChecks.command(context, "livemods on " + Late.ID);
		equal("switched on again", Seen.all(true), look(context));
		equal("not told twice", List.of(1, 1, 1, chunks), List.of(Late.clientStarts, Late.serverStarts, Late.reads, Late.chunks));
		fail(context, "the game", wanted -> Late.failsGame = wanted);
		fail(context, "the world", wanted -> Late.failsWorld = wanted);
	}

	/** The game goes on without the mod, and the player may try it again. */
	private static void fail(ClientGameTestContext context, String what, Consumer<Boolean> broken) {
		broken.accept(true);
		context.waitTicks(10);
		equal("after an error in " + what, Seen.all(false), look(context));
		broken.accept(false);
		AddingChecks.command(context, "livemods on " + Late.ID);
		equal("on again after an error in " + what, Seen.all(true), look(context));
	}

	/** The world and the player have to agree on an item that came late. */
	private static int take(ClientGameTestContext context) {
		context.runOnClient(client -> {
			var world = client.getSingleplayerServer();
			world.execute(() -> world.getCommands().performPrefixedCommand(world.createCommandSourceStack(), "give @a " + Late.ID + ":thing 3"));
		});
		context.waitTicks(20);
		return context.computeOnClient(client -> client.player.getInventory().countItem(Late.thing));
	}

	private static Once once(ClientGameTestContext context) {
		return context.computeOnClient(client -> new Once(Late.clientStarts, Late.serverStarts, Late.joins, Late.reads, Late.chunks > 0, Late.entities > 0,
				I18n.get(Late.KEY.getName()), client.getResourceManager().getResource(Late.PICTURE).isPresent()));
	}

	private static Seen look(ClientGameTestContext context) {
		int ticks = Late.ticks;
		int mixin = Late.mixinTicks;
		int frames = Late.frames;
		context.getInput().pressKey(InputConstants.KEY_F7);
		context.waitTicks(5);
		boolean key = context.computeOnClient(client -> Late.KEY.consumeClick());
		boolean command = ClientCommandManager.getActiveDispatcher().getRoot().getChild(Late.COMMAND) != null;
		return new Seen(Late.ticks > ticks, Late.mixinTicks > mixin, Late.frames > frames, key, command);
	}

	private static void equal(String what, Object expected, Object actual) {
		if (!expected.equals(actual)) throw new AssertionError(what + ": expected " + expected + " but was " + actual);
	}
}
