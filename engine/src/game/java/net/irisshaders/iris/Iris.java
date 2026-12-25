package net.irisshaders.iris;

import java.util.ArrayList;
import java.util.List;

/** Stands in for the one of Iris, as far as LiveMods uses it. */
public final class Iris {
	public static final List<String> DONE = new ArrayList<>();

	private Iris() {
	}

	public static void reload() {
		destroyEverything();
		DONE.add("load");
	}

	private static void destroyEverything() {
		DONE.add("destroy");
	}
}
