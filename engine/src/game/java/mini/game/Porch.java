package mini.game;

import java.util.ArrayList;
import java.util.List;

/** Mods from the start and mods that join later want the same places in here. */
public class Porch {
	public final List<String> log = new ArrayList<>();
	private int lamps = 2;

	public Porch() {
		this(4);
		log.add("made");
	}

	public Porch(int lamps) {
		this.lamps = lamps;
	}

	public String wrapped(String text) {
		return join("wrapped", text);
	}

	public String called(String text) {
		return join("called", text);
	}

	public String redirected(String text) {
		return join("redirected", text);
	}

	public int lamps() {
		return lamps;
	}

	public String title() {
		return join("the", "porch");
	}

	private static String join(String a, String b) {
		return a + ' ' + b;
	}
}
