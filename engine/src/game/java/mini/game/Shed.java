package mini.game;

/** Gets most of what it can do from its parent and an interface. */
public class Shed extends Body implements Named {
	public int empty() {
		return super.weight();
	}
}
