package dev.qdhshamiro.livemods.engine.change;

/** A file that gets another name or place. Both paths start at the folder of the game and use {@code /}. */
public record Move(String from, String to) {
	Move back() {
		return new Move(to, from);
	}
}
