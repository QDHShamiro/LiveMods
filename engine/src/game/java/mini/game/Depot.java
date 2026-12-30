package mini.game;

import java.util.ArrayList;
import java.util.List;

/** The game fills it once, at its start. */
public final class Depot {
	public static final List<String> TOOLS = new ArrayList<>();
	private static boolean isOpen;

	private Depot() {
	}

	public static void start() {
		if (isOpen) return;
		isOpen = true;
		Rack.fill();
	}
}
