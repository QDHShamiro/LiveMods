package mod.m;

import mini.game.Chest;

/** Replaces what only its parent could change, and still builds on it. */
public class GoldChest extends Chest {
	@Override
	public String lid() {
		return "gold " + super.lid();
	}

	@Override
	public String latch(int turns) {
		return "tight " + super.latch(turns + 1);
	}
}
