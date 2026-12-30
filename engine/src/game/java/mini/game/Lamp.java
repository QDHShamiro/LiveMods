package mini.game;

import java.util.ArrayList;
import java.util.List;

/** Goes dark without its oil. */
public class Lamp {
	private static int[] sines = {3, 4};
	private final List<String> oil;
	private final List<String> wick;

	public Lamp() {
		oil = new ArrayList<>(List.of("oil"));
		wick = fresh("wick");
	}

	private static List<String> fresh(String text) {
		return List.of(text);
	}

	public String shine() {
		return oil.get(0) + ' ' + wick.get(0) + ' ' + sines[0];
	}

	public boolean isFull() {
		return oil != null;
	}
}
