package mod.a;

import mini.game.Listener;

public final class ModA {
	private ModA() {
	}

	public static Listener listener(String name) {
		return log -> log.add(name);
	}
}
