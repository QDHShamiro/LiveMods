package mod.b;

import mini.game.Listener;

public final class ModB {
	private ModB() {
	}

	public static Listener listener(String name) {
		return log -> log.add(name);
	}
}
