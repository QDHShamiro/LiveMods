package mini.game;

public class Chest extends Body {
	public String lid() {
		return "lid";
	}

	public String latch(int turns) {
		return "latch" + turns;
	}

	public String look() {
		return lid() + ", " + latch(2);
	}
}
