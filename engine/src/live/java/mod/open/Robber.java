package mod.open;

import mini.game.Safe;
import mini.game.Vault;

public class Robber {
	public static int size() {
		return new BigSafe().size();
	}

	public static String locks() {
		return new BigSafe().locks();
	}

	public static int rob() {
		Safe safe = new BigSafe();
		return safe.vault().gold() + new Vault().gold();
	}
}
