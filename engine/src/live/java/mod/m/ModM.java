package mod.m;

import mini.game.Chest;
import mini.game.Room;

public class ModM {
	public static String look() {
		return new GoldChest().look();
	}

	public static String own() {
		return new OwnChest().look();
	}

	public static Room dirty() {
		return new DirtyRoom();
	}

	public static String peek(Chest chest) {
		return chest.lid() + ", " + chest.latch(5);
	}
}
