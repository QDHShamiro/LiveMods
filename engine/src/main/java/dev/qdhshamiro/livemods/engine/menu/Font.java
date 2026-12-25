package dev.qdhshamiro.livemods.engine.menu;

/** The letters of the menu. {@code scripts/fonts.py} makes the files. */
public enum Font {
	SMALL("small", 7), BODY("body", 8), BOLD("bold", 8), TITLE("title", 12), ICON("icon", 9), BIG_ICON("big_icon", 14);

	/** Followed by the number of pixels in one unit, for example {@code small_2}. */
	public final String file;
	public final int size;

	Font(String file, int size) {
		this.file = file;
		this.size = size;
	}

	/** How far the baseline is below the middle of a line, so that text looks centered. */
	float drop() {
		return this == ICON || this == BIG_ICON ? size / 2f : size * 0.36f;
	}
}
