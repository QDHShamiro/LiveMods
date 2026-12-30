package dev.qdhshamiro.livemods.part;

import java.util.BitSet;

import net.minecraft.client.Minecraft;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;

/** Tells new mods once what happened before they came, right after they went on. */
abstract class LatePart implements SwitchBoard.Part {
	private final BitSet waiting = new BitSet();

	@Override
	public final void joined(BitSet gates) {
		waiting.or(gates);
		expect(Minecraft.getInstance(), gates);
	}

	@Override
	public final void after(BitSet gates, boolean on) {
		if (!on || !gates.intersects(waiting)) return;
		BitSet mods = (BitSet) gates.clone();
		mods.and(waiting);
		waiting.andNot(mods);
		tell(Minecraft.getInstance(), mods);
	}

	/** New mods go on in a moment. */
	void expect(Minecraft client, BitSet mods) {
	}

	abstract void tell(Minecraft client, BitSet mods);
}
