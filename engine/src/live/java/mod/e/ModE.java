package mod.e;

import mini.game.Cellar;
import mini.game.Room;
import mod.f.Shelf;
import net.fabricmc.api.ModInitializer;

/** Needs another mod and reaches into closed parts of classes that are loaded. */
public class ModE implements ModInitializer {
	public static void early() {
		Shelf.THINGS.add("early e");
	}

	@Override
	public void onInitialize() {
		Shelf.THINGS.add("main of e");
	}

	public static String peek(Room room) {
		room.size++;
		return room.clean(" size ") + room.size;
	}

	/** The method is in the parent of the class that this code names. */
	public static String peek(Cellar cellar) {
		return cellar.clean(" cellar ");
	}

	public static Room make(String owner) {
		return new Room(owner);
	}
}
