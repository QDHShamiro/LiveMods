package mini.game;

/** A parent with methods that a child cannot simply have its own version of. */
public abstract class Tool extends Gear implements Labeled {
	private int uses;

	public final String grip() {
		return "grip";
	}

	public synchronized int count() {
		return ++uses;
	}

	public String use() {
		return "use";
	}
}
