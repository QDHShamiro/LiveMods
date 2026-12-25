package dev.qdhshamiro.livemods.part;

import java.util.BitSet;
//? if <1.21.10 || >=26.4 {
/*import java.util.Map;
import java.util.WeakHashMap;
*///?}

import com.mojang.brigadier.CommandDispatcher;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.impl.command.client.ClientCommandInternals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.commands.CommandBuildContext;
//? if <1.21.10 || >=26.4 {
/*import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
*///?}

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;

/** Client commands are registered once per join. When they change in between, all of them have to register again. */
public final class CommandPart implements SwitchBoard.Part {
	//? if <1.21.10 || >=26.4 {
	/*// The commands of each server, Fabric puts the ones of the client next to them. Only the versions between keep them on their own.
	public static final Map<Connection, ClientboundCommandsPacket> RECEIVED = new WeakHashMap<>();
	*///?}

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
		//? if >=1.21.10 && <26.4 {
		if (((ClientCommandInternals.LastReceivedCommandsPacketAccessor) connection).fabric_api$getLastReceivedCommandsPacket() != null) {
			ClientCommandManager.refreshCommandCompletions();
		}
		//?} else {
		/*ClientboundCommandsPacket last = RECEIVED.get(connection.getConnection());
		if (last != null) connection.handleCommands(last);
		*///?}
	}
}
