package dev.qdhshamiro.livemods.engine.change;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Something the player did, with all that is needed to take it back.
 *
 * @param mod   the mod they clicked on, or the name of the profile
 * @param on    ids of all mods that went on
 * @param off   ids of all mods that went off
 * @param moves files that move when the game ends, because it keeps them locked until then. Those of {@link Kind#ADD}
 *              are there already
 */
public record Change(Kind kind, String mod, List<String> on, List<String> off, List<Move> moves) {
	public enum Kind { ON, OFF, ADD, REMOVE, UPDATE, PROFILE }

	/** The opposite, with the files in the opposite order. */
	Change back() {
		List<Move> back = new ArrayList<>();
		moves.forEach(move -> back.add(move.back()));
		Collections.reverse(back);
		return new Change(kind, mod, off, on, back);
	}

	boolean isComplete() {
		return kind != null && mod != null && on != null && off != null && moves != null && moves.stream().allMatch(Change::isComplete);
	}

	static boolean isComplete(Move move) {
		return move != null && move.from() != null && move.to() != null;
	}
}
