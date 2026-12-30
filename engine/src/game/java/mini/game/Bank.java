package mini.game;

/** Two mods change it, one after the other. */
public class Bank {
	private static int doubled(int coins) {
		return coins * 2;
	}

	public String open() {
		return "open " + doubled(1);
	}
}
