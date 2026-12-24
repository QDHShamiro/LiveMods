package dev.qdhshamiro.livemods.part;

import java.util.BitSet;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/** Keys of switched off mods stay in the options, so the choice of the player is not lost, but pressing them does nothing. */
public final class KeyPart implements SwitchBoard.Part {
	/** What a key can do while LiveMods is there. */
	public interface Releasable {
		void livemods$release();
	}

	@Override
	public String name() {
		return "keys";
	}

	@Override
	public void after(BitSet gates, boolean on) {
		boolean changed = false;
		for (KeyMapping key : Minecraft.getInstance().options.keyMappings) {
			if (!ModOwners.isFrom(key, gates)) continue;
			((Releasable) key).livemods$release();
			changed = true;
		}
		if (changed) KeyMapping.resetMapping();
	}
}
