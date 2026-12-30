package mini.game;

/** Is there before anything in the game is heated. */
public class Stove {
	public static boolean isOn(Object pot) {
		return pot instanceof Heated;
	}
}
