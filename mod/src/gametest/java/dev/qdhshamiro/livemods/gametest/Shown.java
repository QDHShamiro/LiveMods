package dev.qdhshamiro.livemods.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** All texts in the last frame of the menu, so that a test finds its way like somebody who can read. */
public final class Shown {
	/** Everything in units of the menu. */
	record Text(String text, float x, float baseline, int scale) {
	}

	private static final List<Text> TEXTS = new ArrayList<>();

	private Shown() {
	}

	public static void clear() {
		TEXTS.clear();
	}

	public static void add(String text, float x, float baseline, int scale) {
		TEXTS.add(new Text(text, x, baseline, scale));
	}

	/** @return the one on top, if there are more */
	static Optional<Text> find(String text) {
		return TEXTS.stream().filter(shown -> shown.text().equals(text)).reduce((below, above) -> above);
	}

	static List<String> all() {
		return TEXTS.stream().map(Text::text).toList();
	}
}
