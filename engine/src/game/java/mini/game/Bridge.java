package mini.game;

/** Without objects. */
public final class Bridge {
	private Bridge() {
	}

	/** Only happens once. */
	public static void lower(int chains) {
		Castle.LOG.add("bridge");
	}
}
