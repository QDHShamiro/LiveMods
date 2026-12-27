package mod.t;

/** Every loader has its own mixin for this. */
public final class Platform {
	private Platform() {
	}

	public static String name() {
		throw new UnsupportedOperationException();
	}
}
