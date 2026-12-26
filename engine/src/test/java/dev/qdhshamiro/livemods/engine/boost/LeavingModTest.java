package dev.qdhshamiro.livemods.engine.boost;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import mini.game.Game;

/** Not every mod has a switch in its mixins. Such a one has to go out of the classes to make room. */
class LeavingModTest {
	private static final Set<String> MIXINS = Set.of("mod-b.mixins.json");

	@Test
	void goesOutOfTheClasses(@TempDir(cleanup = CleanupMode.NEVER) Path folder) throws Exception {
		Game game = new Game();
		assertEquals(16, game.armor());
		String busy = game.busy();
		Boost.start(folder);

		LateMods.retire(MIXINS, "mod-b").run();
		LateMods.join(List.of(), List.of(), new LateTweaks(), MIXINS);
		assertEquals(16, game.armor(), "taken back, so nothing happens");

		LateMods.retire(MIXINS, "mod-b");
		LateMods.join(List.of(), List.of(), new LateTweaks(), MIXINS);
		assertEquals(15, game.armor());
		assertEquals(15, new Game().armor());
		assertEquals(busy.substring(0, busy.length() - " b".length()), game.busy());
	}
}
