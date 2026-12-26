package mini.game;

/** An interface of the game that code which is loaded already looks for. */
public interface Growable {
	boolean canGrow();

	default String kind() {
		return "plant";
	}
}
