package mini.game;

import java.util.ArrayList;
import java.util.List;

/** A list that the game reads each time it needs it. Mods add to it when the class starts. */
public final class Menu {
	private static final List<String> DISHES = new ArrayList<>();
	private static final String FIRST = add("soup");
	private static int limit = 10;
	private static final String TITLE = " menu ".strip();
	private static final String NOTE = " fresh ".strip();
	private static final String PRICE = " cheap ".strip();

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

	public static String texts() {
		return TITLE + ", " + NOTE + ", " + PRICE;
	}

	public static int limit() {
		return limit;
	}
}
