package dev.qdhshamiro.livemods.engine.restart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.qdhshamiro.livemods.engine.restart.GameCommand.Place;
import dev.qdhshamiro.livemods.engine.restart.SecondGame.State;

class SecondGameTest {
	private static final String JAVA = ProcessHandle.current().info().command().orElseThrow();

	@TempDir
	Path game;
	private Path mods;
	private Process first;

	@BeforeEach
	void firstGame() throws IOException {
		mods = Files.createDirectories(game.resolve("mods"));
		first = new ProcessBuilder(JAVA, "-cp", System.getProperty("java.class.path"), QuickRestartTest.Sleeper.class.getName()).start();
	}

	@AfterEach
	void end() {
		first.destroyForcibly().onExit().join();
	}

	@Test
	void takesOverWhenTheFirstGameEnds() throws Exception {
		Path comes = jar("comes.jar.disabled", "comes");
		Path goes = jar("goes.jar", "goes");
		Map<Path, Path> moves = Map.of(comes, mods.resolve("comes.jar"), goes, mods.resolve("goes.jar.disabled"));
		SecondGame second = start(moves);
		assertTrue(Files.exists(mods.resolve("comes.jar")), "the new game has to find it");
		assertTrue(Files.exists(goes), "the first game still uses it");
		await(second, State.READY);
		assertTrue(second.isStillRight(moves));
		assertFalse(second.isStillRight(Map.of()));

		Map<Path, Path> late = second.handOver(Place.server("example.org"));
		assertEquals(Map.of(goes, mods.resolve("goes.jar.disabled")), late);
		new QuickRestart(game).prepare(first.pid(), late, List.of(), List.of());
		Thread.sleep(500);
		assertFalse(Files.exists(game.resolve("second.txt")), "did not wait for the first game");
		first.destroyForcibly();
		await(second, State.FAILED); // this one ends when it has taken over
		assertEquals(List.of("--quickPlayMultiplayer example.org", "goes", "true"), Files.readAllLines(game.resolve("second.txt")));
	}

	@Test
	void nothingIsLostWithoutIt() throws Exception {
		Path comes = jar("comes.jar.disabled", "comes");
		SecondGame second = start(Map.of(comes, mods.resolve("comes.jar")));
		await(second, State.READY);
		second.stop();
		assertEquals(State.FAILED, second.state());
		assertTrue(Files.exists(comes));
		assertFalse(Files.exists(mods.resolve("comes.jar")));
	}

	@Test
	void twoVersionsOfAModNeedTheOtherWay() throws Exception {
		Path before = jar("a-1.jar", "a");
		Path update = jar("a-2.jar.disabled", "a");
		assertThrows(IOException.class, () -> start(Map.of(before, mods.resolve("a-1.jar.disabled"), update, mods.resolve("a-2.jar"))));
		assertTrue(Files.exists(update));
	}

	/** Free memory, heap taken and heap limit in GB, as they are on such computers. */
	@Test
	void onlyAComputerWithEnoughFreeMemoryLoadsASecondGame() {
		// 8 GB: the system, a browser and the game leave little
		assertFalse(room(2, 1.2, 2));
		assertTrue(room(4, 1.2, 2), "8 GB with nothing else open");
		assertFalse(room(4, 4, 4), "the launcher takes the whole heap at once");
		// 16 GB
		assertTrue(room(8, 2, 4));
		assertFalse(room(6, 6, 10), "a big modpack");
		assertTrue(room(5, 1, 12), "a high limit alone takes nothing");
		// 32 GB
		assertTrue(room(20, 5, 16));
		assertTrue(room(20, 8, Long.MAX_VALUE / (1L << 30)));
		assertFalse(room(10, 8, 16), "the same computer, mostly in use");
	}

	private static boolean room(double free, double heapNow, double heapMost) {
		double gb = 1L << 30;
		return SecondGame.hasRoom((long) (free * gb), (long) (heapNow * gb), (long) (heapMost * gb));
	}

	@Test
	void theNextRestartIsAnOrdinaryOne() throws Exception {
		List<String> beside = GameCommand.beside(List.of("java", "-Xmx2g"), 7, List.of("a", "b"));
		assertEquals(List.of("java", "-Dlivemods.beside=7", "-Dfabric.debug.disableModIds=a,b", "-Xmx2g"), beside);
		assertEquals(List.of("java", "-Xmx2g", "-cp", "x"), GameCommand.of("java", beside.subList(1, 4), "x", List.of(), Place.MENU, false).subList(0, 4));
		assertThrows(IOException.class, () -> GameCommand.beside(beside, 7, List.of()));
	}

	private SecondGame start(Map<Path, Path> moves) throws IOException {
		return SecondGame.start(first.pid(), game, moves, List.of(JAVA, "-cp", System.getProperty("java.class.path"), Second.class.getName()));
	}

	private static void await(SecondGame second, State state) throws InterruptedException {
		for (int i = 0; second.state() != state && i < 300; i++) Thread.sleep(100);
		assertEquals(state, second.state());
	}

	private Path jar(String name, String id) throws IOException {
		Path jar = mods.resolve(name);
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
			out.putNextEntry(new ZipEntry("fabric.mod.json"));
			out.write(("{\"schemaVersion\": 1, \"id\": \"" + id + "\", \"version\": \"1\"}").getBytes());
		}
		return jar;
	}

	static final class Second {
		private Second() {
		}

		public static void main(String[] args) throws Exception {
			Place place = SecondGame.waitForTurn(Path.of(""));
			Files.write(Path.of("second.txt"), List.of(place.option() + " " + place.value(), String.valueOf(System.getProperty("fabric.debug.disableModIds")),
					String.valueOf(Files.exists(Path.of("mods/goes.jar.disabled")))));
		}
	}
}
