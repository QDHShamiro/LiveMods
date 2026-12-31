package mini.game;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Has lists that others fill. */
public final class Larder {
	public static final List<String> JARS = made(Jars::fill);

	private Larder() {
	}

	private static List<String> made(Consumer<List<String>> fills) {
		List<String> list = new ArrayList<>();
		fills.accept(list);
		return list;
	}
}
