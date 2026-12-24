package dev.qdhshamiro.livemods.part;

import java.util.BitSet;

import com.mojang.brigadier.CommandDispatcher;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.impl.command.client.ClientCommandInternals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.commands.CommandBuildContext;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;

/** Client commands are registered once per join. When they change in between, all of them have to register again. */
public final class CommandPart implements SwitchBoard.Part {
	@Override
	public String name() {
		return "commands";
	}

	@Override
	public void after(BitSet gates, boolean on) {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		if (connection == null || ClientCommandManager.getActiveDispatcher() == null) return;
		if (!Listeners.any(ClientCommandRegistrationCallback.EVENT, gates)) return;
		CommandDispatcher<FabricClientCommandSource> dispatcher = new CommandDispatcher<>();
		ClientCommandInternals.setActiveDispatcher(dispatcher);
		ClientCommandRegistrationCallback.EVENT.invoker().register(dispatcher,
				CommandBuildContext.simple(connection.registryAccess(), connection.enabledFeatures()));
		ClientCommandInternals.finalizeInit();
		if (((ClientCommandInternals.LastReceivedCommandsPacketAccessor) connection).fabric_api$getLastReceivedCommandsPacket() != null) {
			ClientCommandManager.refreshCommandCompletions();
		}
	}
}
