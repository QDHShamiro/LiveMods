package mini.game;

import java.util.ArrayList;
import java.util.List;

/** A list that the game reads each time it needs it. Mods add to it when the class starts. */
public final class Menu {
	private static final List<String> DISHES = new ArrayList<>();
	private static final String FIRST = add("soup");
	private static int limit = 10;

	private Menu() {
	}

	private static String add(String dish) {
		DISHES.add(dish);
		return dish;
	}

	public static List<String> dishes() {
		return List.copyOf(DISHES);
	}

	public static String first() {
		return FIRST;
	}

	public static int limit() {
		return limit;
	}
}
