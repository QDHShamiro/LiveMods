package mod.no.vault;

import mini.game.Safe;

public class Robber {
	public static int rob(Safe safe) {
		return safe.vault().gold();
	}
}
