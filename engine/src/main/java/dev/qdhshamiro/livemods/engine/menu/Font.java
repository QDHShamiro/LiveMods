package dev.qdhshamiro.livemods.engine.menu;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/** The letters of the menu. {@code scripts/fonts.py} makes the files. */
public enum Font {
	SMALL("small", 7), BODY("body", 8), BOLD("bold", 8), TITLE("title", 12), ICON("icon", 9), BIG_ICON("big_icon", 14);

	private static final BitSet LETTERS = new BitSet();

	static {
		try (InputStream in = Font.class.getResourceAsStream("/assets/livemods/font/letters.txt")) {
			new String(in.readAllBytes(), StandardCharsets.UTF_8).codePoints().forEach(LETTERS::set);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Followed by the number of pixels in one unit, for example {@code small_2}. */
	public final String file;
	public final int size;

	Font(String file, int size) {
		this.file = file;
		this.size = size;
	}

	/**
	 * A piece of a text in one font.
	 *
	 * @param ours false if the menu has no letters for this and the game has to help with its own font
	 */
	public record Run(String text, boolean ours) {
	}

	/** Cuts a text where the font has to change, for example for a name in Chinese. */
	public List<Run> runs(String text) {
		List<Run> runs = new ArrayList<>(1);
		int from = 0;
		for (int i = 0; i < text.length(); ) {
			int next = i + Character.charCount(text.codePointAt(i));
			if (next == text.length() || has(text.codePointAt(i)) != has(text.codePointAt(next))) {
				runs.add(new Run(text.substring(from, next), has(text.codePointAt(i))));
				from = next;
			}
			i = next;
		}
		return runs;
	}

	private boolean has(int letter) {
		return isIcon() || LETTERS.get(letter);
	}

	private boolean isIcon() {
		return this == ICON || this == BIG_ICON;
	}

	/** How far the baseline is below the middle of a line, so that text looks centered. */
	float drop() {
		return isIcon() ? size / 2f : size * 0.36f;
	}
}
