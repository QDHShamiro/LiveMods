package dev.qdhshamiro.livemods.engine.gate;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLongArray;

/**
 * The switches themselves. Every hook a mod puts into the game asks {@link #on(int)} first, so this class is
 * called from transformed game code and has to stay small, static and free of game classes.
 */
public final class Gates {
	public static final int MAX_MODS = 8192;
	public static final int MAX_TRACED_HOOKS = 1 << 16;
	public static final boolean TRACE = Boolean.getBoolean("livemods.trace");

	private static final VarHandle CELL = MethodHandles.arrayElementVarHandle(byte[].class);
	private static final byte[] OFF = new byte[MAX_MODS];
	private static final AtomicLongArray RUNS = new AtomicLongArray(TRACE ? MAX_TRACED_HOOKS : 0);

	private static final Map<String, Integer> INDEX = new HashMap<>();
	private static final List<String> NAMES = new ArrayList<>();
	/** Switches of copies that have been replaced. */
	private static final BitSet RETIRED = new BitSet();

	private Gates() {
	}

	/** Called by transformed code. Opaque, so another thread sees a flip at its next call and a loop cannot cache it. */
	public static boolean on(int gate) {
		return (byte) CELL.getOpaque(OFF, gate) == 0;
	}

	/** Called by transformed code behind an open gate, only with {@code -Dlivemods.trace=true}. */
	public static void ran(int hook) {
		if (hook < RUNS.length()) RUNS.incrementAndGet(hook);
	}

	public static long runs(int hook) {
		return hook < RUNS.length() ? RUNS.get(hook) : 0;
	}

	public static synchronized int gateOf(String modId) {
		Integer known = INDEX.get(modId);
		if (known != null) return known;
		int gate = NAMES.size();
		if (gate == MAX_MODS) throw new IllegalStateException("more than " + MAX_MODS + " mods");
		NAMES.add(modId);
		INDEX.put(modId, gate);
		return gate;
	}

	/**
	 * Another copy of the mod is coming. It gets a switch of its own, this one stays shut for good.
	 *
	 * @return the name the old switch has now
	 */
	public static synchronized String retire(String modId) {
		int gate = gateOf(modId);
		CELL.setVolatile(OFF, gate, (byte) 1);
		String gone = modId + '#' + gate;
		NAMES.set(gate, gone);
		INDEX.remove(modId);
		INDEX.put(gone, gate);
		RETIRED.set(gate);
		return gone;
	}

	/** The new copy did not come, the old one gets its name back. */
	public static synchronized void revive(String gone) {
		String modId = gone.substring(0, gone.lastIndexOf('#'));
		if (INDEX.containsKey(modId)) retire(modId);
		int gate = INDEX.remove(gone);
		NAMES.set(gate, modId);
		INDEX.put(modId, gate);
		RETIRED.clear(gate);
	}

	public static synchronized boolean isRetired(int gate) {
		return RETIRED.get(gate);
	}

	public static synchronized String nameOf(int gate) {
		return NAMES.get(gate);
	}

	public static void set(String modId, boolean on) {
		int gate = gateOf(modId);
		if (!on) Taken.giveBack(gate);
		CELL.setVolatile(OFF, gate, (byte) (on ? 0 : 1));
		// other threads may have made something just before the switch
		if (on) Taken.takeAgain(gate);
		else Taken.giveBack(gate);
	}

	/** Turns everybody on who can. @return who was off */
	public static synchronized BitSet openAll() {
		BitSet closed = new BitSet();
		for (int gate = 0; gate < NAMES.size(); gate++) {
			if (on(gate) || RETIRED.get(gate) || HookRegistry.isStuck(NAMES.get(gate))) continue;
			closed.set(gate);
			CELL.setVolatile(OFF, gate, (byte) 0);
		}
		return closed;
	}

	/** @return the mods that are off */
	public static synchronized List<String> off() {
		return NAMES.stream().filter(name -> !on(INDEX.get(name)) && !RETIRED.get(INDEX.get(name))).toList();
	}

	public static boolean isOn(String modId) {
		return on(gateOf(modId));
	}
}
