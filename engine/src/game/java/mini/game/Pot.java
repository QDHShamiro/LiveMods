package mini.game;

public class Pot {
	private final int size;
	protected String content;

	protected Pot(int size) {
		this.size = size;
	}

	public int size() {
		return size;
	}
}
