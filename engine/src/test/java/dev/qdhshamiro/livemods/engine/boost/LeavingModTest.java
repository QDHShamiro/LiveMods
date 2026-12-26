package dev.qdhshamiro.livemods.engine.boost;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.spongepowered.asm.mixin.FabricUtil;

import dev.qdhshamiro.livemods.engine.boot.AlwaysOn;
import mini.game.Drum;
import mini.game.Game;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;

/** Not every mod has a switch in its mixins. Such a one has to go out of the classes to make room. */
class LeavingModTest {
	private static final Set<String> MIXINS = Set.of("mod-b.mixins.json");
	private static final Set<String> DRUM = Set.of("drum-b.mixins.json");

	/** Made while the mod was there. */
	private static Game game;
	private static Drum drum;

	@BeforeAll
	static void gameRuns(@TempDir(cleanup = CleanupMode.NEVER) Path folder) throws Exception {
		game = new Game();
		drum = new Drum();
		assertEquals(16, game.armor());
		assertEquals("bumbb", drum.hit());
		Boost.start(folder);
	}

	@Test
	void goesOutOfTheClasses() throws Exception {
		String busy = game.busy();
		LateMods.retire(MIXINS, "mod-b").run();
		LateMods.join(List.of(), List.of(), new LateTweaks(), MIXINS);
		assertEquals(16, game.armor(), "taken back, so nothing happens");

		LateMods.retire(MIXINS, "mod-b");
		LateMods.join(List.of(), List.of(), new LateTweaks(), MIXINS);
		assertEquals(15, game.armor());
		assertEquals(15, new Game().armor());
		assertEquals(busy.substring(0, busy.length() - " b".length()), game.busy());
	}

	/** Java takes no field out of a loaded class, and the next mod may have one with the same name. */
	@Test
	void leavesItsFieldsBehind() throws Exception {
		List<Path> next = Stream.of(System.getProperty("mini.modC").split(File.pathSeparator)).map(Path::of).toList();
		next.forEach(FabricLauncherBase.getLauncher()::addToClassPath);
		LateMods.retire(DRUM, "mod-b");
		AlwaysOn.MODS.joins("drum-c");
		LateMods.join(List.of(new MixinFile("drum-c.mixins.json", "drum-c", FabricUtil.COMPATIBILITY_LATEST)), next, new LateTweaks(), DRUM);
		assertEquals("bumcc", drum.hit());
		assertEquals("bumccc", drum.hit());
		assertEquals("bumcc", new Drum().hit());
	}
}
