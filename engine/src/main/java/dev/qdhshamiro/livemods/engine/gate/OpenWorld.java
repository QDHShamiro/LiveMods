package dev.qdhshamiro.livemods.engine.gate;

import java.util.Collection;
import java.util.Set;

/**
 * Some mods bring their own way to keep track of the chunks or the light of a world. Neither way knows what the other one has done, so
 * an open world has to close before such a mod goes on or off. It opens again right after that.
 */
public final class OpenWorld {
	/** What the game knows about it. */
	public interface Door {
		boolean isOpen();

		/** @return names of the classes that keep track of the chunks and the light */
		Set<String> heart();

		/**
		 * Closes the world. It opens again by itself once the change is over.
		 *
		 * @return false if that is not possible. Then the player knows why
		 */
		boolean close();
	}

	private static volatile Door door;

	private OpenWorld() {
	}

	/** @param door null if there are no worlds */
	public static void use(Door door) {
		OpenWorld.door = door;
	}

	/** Whether a world is open that one of these mods would break. */
	public static boolean isInTheWayOf(Collection<String> mods) {
		Door now = door;
		if (now == null || !now.isOpen()) return false;
		Set<String> heart = now.heart();
		return mods.stream().flatMap(mod -> HookRegistry.of(mod).stream()).anyMatch(hook -> hook.kind() == Kind.OVERWRITE && heart.contains(hook.target()));
	}

	/** @return false if the world has to stay open */
	public static boolean close() {
		return door.close();
	}
}
