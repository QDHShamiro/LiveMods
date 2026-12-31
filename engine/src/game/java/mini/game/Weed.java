package mini.game;

/** Others ask its static method, and that can be before anybody looks at one of the objects. */
public class Weed {
	private int height = 1;

	public static String advice() {
		return "leave it";
	}

	public int height() {
		return height;
	}
}
