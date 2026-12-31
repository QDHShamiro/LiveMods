package mini.game;

import java.util.List;

/** Only the start of {@link Larder} calls it. */
public final class Jars {
	private Jars() {
	}

	public static void fill(List<String> jars) {
		jars.add("jam");
	}
}
