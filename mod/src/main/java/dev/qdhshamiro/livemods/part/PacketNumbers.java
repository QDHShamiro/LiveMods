package dev.qdhshamiro.livemods.part;

//? if >=1.21.5 {
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.server.MinecraftServer;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.mixin.ConnectionAccess;
import dev.qdhshamiro.livemods.mixin.PacketDecoderAccess;
import dev.qdhshamiro.livemods.mixin.PacketEncoderAccess;
import dev.qdhshamiro.livemods.mixin.PacketListAccess;

/**
 * Some mods put packets of their own into the list of the game. An open world has numbered its packets when it was
 * opened, so the new ones get the next numbers there. All others keep theirs, some may be on their way.
 */
public final class PacketNumbers implements SwitchBoard.Part {
	/** Only packets of the game ask for it, and those are there already. */
	private static final GameProtocols.Context ANYBODY = new GameProtocols.Context() {
		public boolean hasInfiniteMaterials() {
			return true;
		}

		public boolean canUseCommandBlocks() {
			return true;
		}
	};

	@Override
	public String name() {
		return "packet numbers";
	}

	@Override
	public void after(BitSet gates, boolean on) {
		if (!on) return;
		Minecraft client = Minecraft.getInstance();
		if (client.getConnection() != null) addNew(client.getConnection().getConnection(), client.getConnection().registryAccess());
		MinecraftServer server = client.getSingleplayerServer();
		if (server == null) return;
		for (Connection each : server.getConnection().getConnections().toArray(Connection[]::new)) addNew(each, server.registryAccess());
	}

	private static void addNew(Connection connection, RegistryAccess registries) {
		Channel channel = ((ConnectionAccess) connection).livemods$channel();
		if (channel == null) return;
		for (Map.Entry<String, ChannelHandler> each : channel.pipeline()) {
			if (each.getValue() instanceof PacketEncoderAccess encoder) addNew(encoder.livemods$protocol(), registries);
			else if (each.getValue() instanceof PacketDecoderAccess decoder) addNew(decoder.livemods$protocol(), registries);
		}
	}

	private static void addNew(ProtocolInfo<?> open, RegistryAccess registries) {
		if (open.id() != ConnectionProtocol.PLAY) return;
		var buffers = RegistryFriendlyByteBuf.decorator(registries);
		ProtocolInfo<?> now = open.flow() == PacketFlow.CLIENTBOUND ? GameProtocols.CLIENTBOUND_TEMPLATE.bind(buffers) : GameProtocols.SERVERBOUND_TEMPLATE.bind(buffers, ANYBODY);
		if (!((Object) open.codec() instanceof PacketListAccess old) || !((Object) now.codec() instanceof PacketListAccess next)) return;
		List<Object> all = new ArrayList<>(old.livemods$all());
		Object2IntMap<Object> numbers = new Object2IntOpenHashMap<>(old.livemods$numbers());
		numbers.defaultReturnValue(old.livemods$numbers().defaultReturnValue());
		for (Object2IntMap.Entry<Object> each : next.livemods$numbers().object2IntEntrySet()) {
			if (numbers.containsKey(each.getKey())) continue;
			numbers.put(each.getKey(), all.size());
			all.add(next.livemods$all().get(each.getIntValue()));
		}
		if (all.size() == old.livemods$all().size()) return;
		// whoever reads has to know a number before somebody writes it
		old.livemods$setAll(List.copyOf(all));
		old.livemods$setNumbers(numbers);
	}
}
//?}
