package mini.game;

/** Like in some libraries, a mod has to say how that works in this version. */
public final class Tap {
	private Tap() {
	}

	public static String pour(int cups) {
		throw new AssertionError("a mixin does that, not for " + cups);
	}
}
