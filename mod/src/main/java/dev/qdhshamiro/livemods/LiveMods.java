package dev.qdhshamiro.livemods;

import java.util.List;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;

import dev.qdhshamiro.livemods.command.LiveModsCommand;
import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.change.Changes;
import dev.qdhshamiro.livemods.part.ChunkPart;
import dev.qdhshamiro.livemods.part.CommandPart;
import dev.qdhshamiro.livemods.part.KeyPart;
import dev.qdhshamiro.livemods.part.PacketPart;
import dev.qdhshamiro.livemods.part.SessionPart;
import dev.qdhshamiro.livemods.restart.FirstTick;

public final class LiveMods implements ClientModInitializer {
	private static Changes changes;

	/** What the player changed. Belongs to the main thread of the game. */
	public static Changes changes() {
		return changes;
	}

	@Override
	public void onInitializeClient() {
		changes = new Changes(FabricLoader.getInstance().getGameDir());
		// the session comes last, a mod that joins again wants its keys, packets and commands back
		List.of(new KeyPart(), new PacketPart(), new CommandPart(), new ChunkPart(), new SessionPart()).forEach(SwitchBoard::add);
		LiveModsCommand.register();
		ClientTickEvents.END_CLIENT_TICK.register(new FirstTick());
	}
}
