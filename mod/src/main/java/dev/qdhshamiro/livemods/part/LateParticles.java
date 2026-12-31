package dev.qdhshamiro.livemods.part;

//? if >=26.4 {
/*import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.Queue;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.gate.Gates;

// Some mods say how a particle looks before they register it. At the start of the game Fabric API waits with that until
// all mods are ready, but later it wants to know the name of the particle at once.
public final class LateParticles implements SwitchBoard.Part {
	private static final Queue<Runnable> WAITING = new ArrayDeque<>();

	// @return false if nobody can wait for the name
	public static boolean wait(Runnable registering) {
		return Gates.isStarting() && WAITING.add(registering);
	}

	@Override
	public String name() {
		return "particles";
	}

	@Override
	public void started(BitSet gates, String key) {
		int count = WAITING.size();
		for (int i = 0; i < count; i++) WAITING.remove().run();
	}

	@Override
	public void joined(BitSet gates) {
		WAITING.clear();
	}
}
*///?}
