package dev.qdhshamiro.livemods.engine.menu;

/** Text the player can change. */
final class TextBox {
	private static final int LONGEST = 200;

	private final StringBuilder text = new StringBuilder();
	private int caret;

	String text() {
		return text.toString();
	}

	int caret() {
		return caret;
	}

	void set(String value) {
		text.setLength(0);
		caret = 0;
		insert(value);
	}

	void insert(String more) {
		String clean = more.replaceAll("\\p{Cntrl}", "");
		clean = clean.substring(0, Math.min(clean.length(), LONGEST - text.length()));
		text.insert(caret, clean);
		caret += clean.length();
	}

	/** @param word whether control was down, then everything up to the next word counts */
	void press(Input.Key key, boolean word) {
		switch (key) {
			case LEFT -> caret = step(-1, word);
			case RIGHT -> caret = step(1, word);
			case HOME -> caret = 0;
			case END -> caret = text.length();
			case BACKSPACE -> {
				int from = step(-1, word);
				text.delete(from, caret);
				caret = from;
			}
			case DELETE -> text.delete(caret, step(1, word));
			default -> {
			}
		}
	}

	private int step(int direction, boolean word) {
		int at = caret;
		do {
			int next = at + direction;
			if (next < 0 || next > text.length()) break;
			at = next;
			if (at > 0 && at < text.length() && Character.isLowSurrogate(text.charAt(at))) at += direction;
		} while (word && at > 0 && at < text.length() && !(text.charAt(at - 1) == ' ' && text.charAt(at) != ' '));
		return at;
	}
}
