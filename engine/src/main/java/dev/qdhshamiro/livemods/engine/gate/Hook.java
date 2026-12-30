package dev.qdhshamiro.livemods.engine.gate;

import java.util.List;

/**
 * One place where a mod reaches into the game.
 *
 * @param id     running number, also the slot in {@link Gates#runs(int)}
 * @param mixin  class name of the mixin
 * @param target class name of the changed class
 * @param method name and descriptor of the merged method
 * @param into   name and descriptor of the methods of the game that call it in this class
 * @param note   why the outcome is not {@link Outcome#GATED}, otherwise empty
 */
public record Hook(int id, String modId, String mixin, String target, String method, List<String> into, Kind kind, Outcome outcome, String note) {
	public enum Outcome {
		/** Off means the game behaves as if the hook was never there. */
		GATED,
		/** Off works, but hooks of other mods inside the replaced method pause as well. */
		PARTIAL,
		/** Keeps running on purpose: it only prepares fields the mod added, so that switching on later is safe. */
		KEPT,
		/** Took something away from the game, which gets it back when the mod goes off. The mod keeps what the world has instead. */
		TAKEN,
		/** Cannot be switched off this way. */
		OPEN,
		/** Took something away from the game. From now on its mod can only change with a restart, or the game crashes. */
		STUCK
	}
}
