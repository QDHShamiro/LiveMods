package mini.game;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** What it has comes up when the class starts. */
public final class Kitchen {
	/** Java takes its field for unchangeable, too. */
	public record Pan(int size) {
	}

	public enum Heat {
		LOW, HIGH
	}

	private static final List<String> LOG = new ArrayList<>();
	private static final String KNIFE = sharp("knife");
	private static final int BURNERS = Integer.parseInt("4");
	private static final Pan PAN = new Pan(3);
	private static final Map<String, Integer> SHELF = new HashMap<>();
	private static final Supplier<String> SMELL = smell(() -> "bread");
	private static int guests = Integer.parseInt("1");
	private static final String COOK;

	static {
		String name = "anna".trim();
		if (BURNERS > 2) name += " and ben";
		COOK = name;
		SHELF.put("flour", name.length());
	}

	private Kitchen() {
	}

	private static String sharp(String tool) {
		LOG.add(tool);
		return "sharp " + tool;
	}

	private static Supplier<String> smell(Supplier<String> of) {
		return () -> "smells like " + of.get();
	}

	public static void enter() {
		guests++;
	}

	public static int guests() {
		return guests;
	}

	public static List<String> log() {
		return List.copyOf(LOG);
	}

	public static String knife() {
		return KNIFE;
	}

	public static String cook() {
		return COOK;
	}

	public static String smell() {
		return SMELL.get();
	}

	public static Map<String, Integer> shelf() {
		return SHELF;
	}

	/** Runs so often that Java compiles it, with the values of that time inside. */
	public static int heat() {
		int heat = 0;
		for (int i = 0; i < 100; i++) heat += BURNERS * 10 + PAN.size();
		return heat;
	}

	public static Pan pan() {
		return PAN;
	}

	public static String warm(Heat heat) {
		return switch (heat) {
			case LOW -> "warm";
			case HIGH -> "hot";
			default -> "something else";
		};
	}
}
