package mini.game;

/** A child of a class that gets new members later. */
public class Cellar extends Room {
	@Override
	public String describe() {
		return "cellar under a " + super.describe();
	}
}
