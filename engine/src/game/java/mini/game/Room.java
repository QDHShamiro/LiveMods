package mini.game;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Loaded before the mods that join later. No mod has touched it until then. */
public class Room extends Body {
	private static final String KIND = "room".trim();
	private static int made;

	protected String owner = "nobody";
	private final List<String> things = new ArrayList<>();
	private int size = 4;

	public Room() {
		made++;
	}

	public Room(int size) {
		this();
		this.size = size;
	}

	private Room(String owner) {
		this.owner = owner;
	}

	public static Room of(String owner) {
		return new Room(owner);
	}

	public static String kind() {
		return KIND;
	}

	public void put(String thing) {
		things.add(thing);
	}

	public List<String> sorted() {
		return things.stream().map(this::clean).sorted().toList();
	}

	private String clean(String thing) {
		return thing.trim();
	}

	@Override
	public String describe() {
		return "room";
	}

	public Supplier<String> later() {
		return () -> owner + size;
	}

	protected int secret(int factor) {
		return factor * size;
	}

	public String open(String key) {
		return secret(key.length()) > 8 ? "open" : "shut";
	}

	public int doors() {
		return 1;
	}

	public int windows(int wanted) {
		return Math.min(wanted, 10);
	}

	public String paint(String color) {
		return color + "!";
	}

	public double height() {
		return 2.5;
	}

	public String sign() {
		return "exit";
	}

	public long price(int days) {
		return days * 10L;
	}
}
