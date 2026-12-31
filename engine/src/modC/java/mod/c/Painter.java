package mod.c;

/** Another mod changes this one. */
public final class Painter {
	private Painter() {
	}

	public static String sign(Object thing) {
		return thing instanceof Marked marked ? marked.mark() : "plain";
	}
}
