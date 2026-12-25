package mod.no.clean;

import mini.game.Room;

public class DirtyRoom extends Room {
	@Override
	public String clean(String thing) {
		return thing;
	}
}
