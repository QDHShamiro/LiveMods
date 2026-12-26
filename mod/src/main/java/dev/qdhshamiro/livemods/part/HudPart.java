package dev.qdhshamiro.livemods.part;

import java.util.BitSet;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
//? if >=1.21.4 <1.21.6
//import dev.qdhshamiro.livemods.engine.gate.Gates;

/** The HUD takes every name of an element only once. */
public final class HudPart implements SwitchBoard.Part {
	@Override
	public String name() {
		return "hud";
	}

	@Override
	public void retired(BitSet gates) {
		//? if >=1.21.6
		HudSwitch.forget(gates);
	}

	@Override
	public String keeps(String modId) {
		// the layers of these versions cannot be taken out from here
		//? if >=1.21.4 <1.21.6
		//if (LayerSwitch.hasAdded(Gates.gateOf(modId))) return modId + " draws layers on the screen, changing it needs a restart";
		return null;
	}
}
