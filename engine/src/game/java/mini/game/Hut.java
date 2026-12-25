package mini.game;

/** Has its own version of what a mod may give to its parent. */
public class Hut extends Shed {
	@Override
	public String label() {
		return "hut, " + super.label();
	}
}
