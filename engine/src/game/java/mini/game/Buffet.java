package mini.game;

import java.util.ArrayList;
import java.util.List;

/** The game sets it up when all mods are ready. */
public final class Buffet {
	public static final List<String> DISHES = new ArrayList<>();

	static {
		DISHES.add("soup");
	}

	private Buffet() {
	}
}
