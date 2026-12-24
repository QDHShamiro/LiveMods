package dev.qdhshamiro.livemods;

import java.util.List;

import net.fabricmc.api.ClientModInitializer;

import dev.qdhshamiro.livemods.command.LiveModsCommand;
import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.part.ChunkPart;
import dev.qdhshamiro.livemods.part.CommandPart;
import dev.qdhshamiro.livemods.part.KeyPart;
import dev.qdhshamiro.livemods.part.PacketPart;
import dev.qdhshamiro.livemods.part.SessionPart;

public final class LiveMods implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// the session comes last, a mod that joins again wants its keys, packets and commands back
		List.of(new KeyPart(), new PacketPart(), new CommandPart(), new ChunkPart(), new SessionPart()).forEach(SwitchBoard::add);
		LiveModsCommand.register();
	}
}
