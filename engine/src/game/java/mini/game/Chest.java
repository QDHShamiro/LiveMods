package mini.game;

/** Has parts that only it may change. */
public class Chest extends Body {
	private String lid() {
		return "lid";
	}

	String latch(int turns) {
		return "latch" + turns;
	}

	public String look() {
		return lid() + ", " + latch(2);
	}
}
