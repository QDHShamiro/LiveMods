package mini.game;

/** Keeps in a field of its parent what it gets. */
public class Teapot extends Pot {
	public Teapot(String tea) {
		super(2);
		content = tea;
	}

	public String describe() {
		return "a pot of " + content;
	}
}
