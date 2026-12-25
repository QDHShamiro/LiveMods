package mini.game;

/** Nothing touches it before the first mod joins. */
public class Attic extends Body {
	private int boxes = 7;

	@Override
	public String describe() {
		return "attic with " + boxes;
	}

	private String dust(int layers) {
		return "dust" + layers;
	}
}
