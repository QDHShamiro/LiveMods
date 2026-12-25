package mini.game;

import java.util.List;

/** Goes dark if a mod takes its oil away and then does not light it itself. */
public class Lantern {
	private static int[] sines = {3, 4};
	private static int[] cosines = {5, 6};
	private final List<String> oil;
	private final List<String> wick;
	private final List<String> hook;
	private String glass = "clear";

	public Lantern() {
		oil = List.of("oil");
		wick = fresh("wick");
		hook = fresh("hook");
	}

	private static List<String> fresh(String text) {
		return List.of(text);
	}

	public String shine() {
		return oil.get(0) + ' ' + wick.get(0) + ' ' + sines[0] + ' ' + cosines[0];
	}

	public String hook() {
		return hook.get(0);
	}

	public String glass() {
		return glass;
	}
}
