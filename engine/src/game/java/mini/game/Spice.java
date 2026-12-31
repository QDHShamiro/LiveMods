package mini.game;

import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Keeps lists of all its values that it has made at the start. */
public enum Spice {
	SALT(1), PEPPER(4);

	private static final Spice[] ALL = values();
	private static final Map<String, Spice> BY_NAME = byName(Spice::values);

	public static final Finder<Spice> FINDER = new SpiceFinder(values());

	private final int heat;

	Spice(int heat) {
		this.heat = heat;
	}

	private static Map<String, Spice> byName(Supplier<Spice[]> all) {
		return Stream.of(all.get()).collect(Collectors.toMap(Spice::name, Function.identity()));
	}

	public int heat() {
		return heat;
	}

	public static int count() {
		return ALL.length;
	}

	public static Spice find(String name) {
		return BY_NAME.get(name);
	}

	public String taste() {
		return switch (this) {
			case SALT -> "salty";
			case PEPPER -> "hot";
			default -> "strange";
		};
	}
}
