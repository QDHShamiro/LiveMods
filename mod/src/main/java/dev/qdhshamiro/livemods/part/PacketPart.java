package dev.qdhshamiro.livemods.part;

import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.resources.Identifier;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/** Takes the packet receivers of switched off mods away. Fabric API tells the other side, so it stops sending. */
public final class PacketPart implements SwitchBoard.Part {
	private static final List<ReceiverStore> GLOBAL = new CopyOnWriteArrayList<>();

	public static void track(ReceiverStore store) {
		GLOBAL.add(store);
	}

	/** @return true if the mod is off and the receiver has to wait */
	public static boolean parks(ReceiverStore store, Identifier channel, Object receiver) {
		if (receiver == null || ModOwners.isOn(ModOwners.remember(receiver))) return false;
		store.livemods$parked().putIfAbsent(channel, receiver);
		return true;
	}

	@Override
	public String name() {
		return "packets";
	}

	@Override
	public void after(BitSet gates, boolean on) {
		for (ReceiverStore store : GLOBAL) {
			move(store, gates, on);
			store.livemods$connections().forEach(connection -> move(connection, gates, on));
		}
	}

	private static void move(ReceiverStore store, BitSet gates, boolean on) {
		Map<Identifier, Object> from = on ? store.livemods$parked() : store.livemods$active();
		Map.copyOf(from).forEach((channel, receiver) -> {
			if (!ModOwners.isFrom(receiver, gates)) return;
			if (on) {
				store.livemods$parked().remove(channel);
				store.livemods$add(channel, receiver);
			} else {
				store.livemods$remove(channel);
				store.livemods$parked().put(channel, receiver);
			}
		});
	}
}
