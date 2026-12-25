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
//? if <1.21.10
//import net.minecraft.network.protocol.game.ClientboundCommandsPacket;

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
		//? if <1.19.3 {
		/*CommandBuildContext context = new CommandBuildContext(connection.registryAccess());
		*///?} else if <26.4 {
		CommandBuildContext context = CommandBuildContext.simple(connection.registryAccess(), connection.enabledFeatures());
		//?} else {
		/*CommandBuildContext context = CommandBuildContext.simple(connection.enabledFeatures());
		*///?}
		ClientCommandRegistrationCallback.EVENT.invoker().register(dispatcher, context);
		//? if <26.4
		ClientCommandInternals.finalizeInit();
		//? else
		//ClientCommandInternals.finalizeInit((FabricClientCommandSource) connection.getSuggestionsProvider());
		//? if >=1.21.10 {
		if (((ClientCommandInternals.LastReceivedCommandsPacketAccessor) connection).fabric_api$getLastReceivedCommandsPacket() != null) {
			ClientCommandManager.refreshCommandCompletions();
		}
		//?} else {
		/*ClientboundCommandsPacket last = ((Received) connection).livemods$commands();
		if (last != null) connection.handleCommands(last);
		*///?}
	}

	//? if <1.21.10 {
	/*// The commands of the server, Fabric puts the ones of the client next to them.
	public interface Received {
		ClientboundCommandsPacket livemods$commands();
	}
	*///?}
}
