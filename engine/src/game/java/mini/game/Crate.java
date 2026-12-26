package mini.game;

/** Has a part that a child outside of the game cannot give it, and no code to look for one. */
public abstract class Crate {
	abstract String mark();

	public String stamp() {
		return "[" + mark() + "]";
	}

	public static String kind() {
		return "crate";
	}
}
