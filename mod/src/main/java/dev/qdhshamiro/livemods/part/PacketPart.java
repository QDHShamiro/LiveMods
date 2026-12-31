package dev.qdhshamiro.livemods.part;

import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

//? if >=1.20.5
import net.fabricmc.fabric.impl.networking.server.ServerNetworkingImpl;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/** Takes the packet receivers of switched off mods away. Fabric API tells the other side, so it stops sending. */
public final class PacketPart implements SwitchBoard.Part {
	private static final List<ReceiverStore> GLOBAL = new CopyOnWriteArrayList<>();
	private static final List<Named> PAYLOADS = new CopyOnWriteArrayList<>();

	/** Kinds of packets that new mods have brought into the running game. */
	private static final Set<Identifier> LATE = ConcurrentHashMap.newKeySet();

	/** A kind of packet a mod has given a name. */
	private record Named(Map<Identifier, ?> types, Identifier id, int gate) {
	}

	public static void track(ReceiverStore store) {
		GLOBAL.add(store);
	}

	public static void named(Map<Identifier, ?> types, Identifier id) {
		PAYLOADS.add(new Named(types, id, ModOwners.ofCaller()));
		if (Gates.isStarting()) LATE.add(id);
	}

	//? if >=1.20.5 {
	/**
	 * Some mods greet their server at the start, when there usually is none. The own world of the player often cannot even
	 * read that and throws the player out.
	 *
	 * @return whether a new mod says something to the own world of the player that nobody there listens to
	 */
	public static boolean isForNobody(Identifier channel) {
		if (!LATE.contains(channel) || Minecraft.getInstance().getSingleplayerServer() == null) return false;
		ReceiverStore server = (ReceiverStore) (Object) ServerNetworkingImpl.PLAY;
		return !knows(server, channel) && server.livemods$connections().stream().noneMatch(connection -> knows(connection, channel));
	}

	private static boolean knows(ReceiverStore store, Identifier channel) {
		return store.livemods$active().containsKey(channel) || store.livemods$parked().containsKey(channel);
	}
	//?}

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

	/** The new copy takes the same names, for the kinds of packets and for their receivers. */
	@Override
	public void retired(BitSet gates) {
		for (ReceiverStore store : GLOBAL) {
			forget(store, gates);
			store.livemods$connections().forEach(connection -> forget(connection, gates));
		}
		PAYLOADS.removeIf(payload -> {
			if (payload.gate() < 0 || !gates.get(payload.gate())) return false;
			payload.types().remove(payload.id());
			return true;
		});
	}

	private static void forget(ReceiverStore store, BitSet gates) {
		Map.copyOf(store.livemods$active()).forEach((channel, receiver) -> {
			if (ModOwners.isFrom(receiver, gates)) store.livemods$remove(channel);
		});
		store.livemods$parked().values().removeIf(receiver -> ModOwners.isFrom(receiver, gates));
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
