package mod.m;

import mini.game.Room;

/** Used through a method reference, which Java never sends to a child. */
public class DirtyRoom extends Room {
	@Override
	public String clean(String thing) {
		return thing + "?";
	}
}
