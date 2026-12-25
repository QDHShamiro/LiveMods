package dev.qdhshamiro.livemods.engine.compat;

import java.util.List;

import mini.game.Listener;

/** Callbacks a library puts around those of other mods. The test loads this as part of one. */
public class Wrapping {
	public static Listener around(Listener inner) {
		return log -> inner.hear(log);
	}

	public static Listener anonymous(Listener inner) {
		return new Listener() {
			@Override
			public void hear(List<String> log) {
				inner.hear(log);
			}
		};
	}

	/** One for all mods, like the listener of Balm that goes through its map. */
	public static Listener shared(List<Listener> all) {
		return log -> all.forEach(listener -> listener.hear(log));
	}
}
