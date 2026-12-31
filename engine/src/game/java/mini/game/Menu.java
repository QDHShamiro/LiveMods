package mini.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** A list that the game reads each time it needs it. Mods add to it when the class starts. */
public final class Menu {
	private static final List<String> DISHES = new ArrayList<>();
	private static final String FIRST = add("soup");
	private static int limit = 10;
	private static final String TITLE = " menu ".strip();
	private static final String NOTE = "fresh".strip();
	private static final String PRICE = "cheap".strip();
	private static final Supplier<String> SPICE = spice("SALT".toLowerCase(Locale.ROOT));
	private static final List<Supplier<String>> SPICES = List.of(SPICE);

	private Menu() {
	}

	private static String add(String dish) {
		DISHES.add(dish);
		return dish;
	}

	/** Its object has only what it was made from, like the packet codecs of the game. */
	private static Supplier<String> spice(String name) {
		return new Supplier<>() {
			@Override
			public String get() {
				return name;
			}
		};
	}

	/** @return from the list that has kept the object from the start */
	public static String spice() {
		return SPICES.get(0).get();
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
