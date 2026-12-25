package dev.qdhshamiro.livemods.engine.restart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuickRestartTest {
	private static final String SECRET = "secret-login-token";
	private static final String JAVA = ProcessHandle.current().info().command().orElseThrow();

	@TempDir
	Path game;
	private Path mods;
	private QuickRestart restart;

	@BeforeEach
	void folders() throws IOException {
		mods = Files.createDirectories(game.resolve("mods"));
		restart = new QuickRestart(game);
	}

	/** The game goes on after the helper is done, and its folder can only be deleted when it has ended. */
	@AfterEach
	void waitForTheGame() throws Exception {
		Path running = game.resolve("running.txt");
		if (!Files.exists(running)) return;
		ProcessHandle.of(Long.parseLong(Files.readString(running))).ifPresent(process -> process.onExit().join());
	}

	@Test
	void movesFilesOnlyAfterTheGameHasEnded() throws Exception {
		Files.writeString(mods.resolve("a.jar"), "a");
		Process running = sleeper();
		Process helper = restart.prepare(running.pid(), Map.of(mods.resolve("a.jar"), mods.resolve("a.jar.disabled")), List.of(), List.of());
		assertFalse(helper.waitFor(1500, TimeUnit.MILLISECONDS), "did not wait for the game");
		assertTrue(Files.exists(mods.resolve("a.jar")));

		running.destroyForcibly();
		end(helper);
		assertEquals(List.of("a.jar.disabled"), names());
		assertEquals(new QuickRestart.Result(false, false, List.of()), restart.takeResult().orElseThrow());
		assertTrue(restart.takeResult().isEmpty(), "told twice");
	}

	@Test
	void startsTheGameAgain() throws Exception {
		Files.writeString(mods.resolve("new.jar.disabled"), "new");
		end(restart.prepare(ended(), Map.of(mods.resolve("new.jar.disabled"), mods.resolve("new.jar")), fakeGame(), List.of()));
		assertEquals(List.of("new.jar"), names());
		assertEquals(List.of("fine --accessToken " + SECRET + " --name two words"), starts());
		assertFalse(restart.takeResult().orElseThrow().rescued());
	}

	@Test
	void takesTheChangesBackWhenTheGameCrashes() throws Exception {
		Files.writeString(mods.resolve("bad.jar.disabled"), "bad");
		Files.writeString(mods.resolve("old.jar"), "old");
		Map<Path, Path> moves = new LinkedHashMap<>();
		moves.put(mods.resolve("bad.jar.disabled"), mods.resolve("bad.jar"));
		moves.put(mods.resolve("old.jar"), mods.resolve("old.jar.disabled"));
		end(restart.prepare(ended(), moves, fakeGame(), List.of()));

		assertEquals(List.of("bad.jar.disabled", "old.jar"), names());
		assertEquals(List.of("crash", "fine"), starts().stream().map(line -> line.split(" ")[0]).toList());
		assertTrue(restart.takeResult().orElseThrow().rescued());
	}

	@Test
	void givesUpWhenItCrashesWithoutChanges() throws Exception {
		Files.writeString(mods.resolve("bad.jar"), "bad");
		end(restart.prepare(ended(), Map.of(), fakeGame(), List.of()));
		assertEquals(1, starts().size());
		assertTrue(restart.takeResult().orElseThrow().crashed());
	}

	@Test
	void neverReplacesAFile() throws Exception {
		Files.writeString(mods.resolve("a.jar"), "new");
		Files.writeString(mods.resolve("a.jar.disabled"), "old");
		end(restart.prepare(ended(), Map.of(mods.resolve("a.jar"), mods.resolve("a.jar.disabled")), List.of(), List.of()));
		assertEquals("old", Files.readString(mods.resolve("a.jar.disabled")));
		assertEquals(1, restart.takeResult().orElseThrow().problems().size());
	}

	@Test
	void leavesEverythingAloneWhenTheGameHangs() throws Exception {
		Files.writeString(mods.resolve("a.jar"), "a");
		Process running = sleeper();
		end(restart.prepare(running.pid(), Map.of(mods.resolve("a.jar"), mods.resolve("a.jar.disabled")), fakeGame(), List.of("-Dlivemods.helper.exitSeconds=1")));
		running.destroyForcibly();
		assertEquals(List.of("a.jar"), names());
		assertTrue(restart.takeResult().isEmpty());
	}

	@Test
	void theLoginIsNeverWrittenDown() throws Exception {
		end(restart.prepare(ended(), Map.of(), fakeGame(), List.of()));
		try (Stream<Path> files = Files.walk(game.resolve("livemods"))) {
			for (Path file : files.filter(Files::isRegularFile).toList()) {
				assertFalse(new String(Files.readAllBytes(file), java.nio.charset.StandardCharsets.ISO_8859_1).contains(SECRET), file.toString());
			}
		}
	}

	@Test
	void helperNeedsNoOtherClass() {
		assertEquals(0, RestartHelper.class.getDeclaredClasses().length);
		assertEquals(null, RestartHelper.class.getResource("RestartHelper$1.class"));
	}

	@Test
	void commandWithoutTheLauncher() {
		List<String> jvm = List.of("-Xmx6144M", "-Dmodrinth.internal.ipc.port=1", "--add-opens=java.base/java.lang.reflect=ALL-UNNAMED",
				"-javaagent:C:\\App Data\\launcher-files\\theseus-09.jar", "-javaagent:C:\\mods\\livemods-boost.jar", "-Djava.class.path=x");
		List<String> game = List.of("--username", "Bob", "--quickPlayMultiplayer", "old.example", "--server=older.example", "--accessToken", SECRET);
		assertEquals(List.of("java", "-Xmx6144M", "--add-opens=java.base/java.lang.reflect=ALL-UNNAMED", "-javaagent:C:\\mods\\livemods-boost.jar",
				"-cp", "a;b", "net.fabricmc.loader.impl.launch.knot.KnotClient", "--username", "Bob", "--accessToken", SECRET, "--quickPlayMultiplayer", "new.example:25566"),
				GameCommand.of("java", jvm, "a;b", game, GameCommand.Place.server("new.example:25566"), false));
		assertFalse(GameCommand.of("java", jvm, "a;b", game, GameCommand.Place.MENU, false).contains("--quickPlayMultiplayer"));
		assertEquals(List.of("--versionType", "modrinth", "--width", "854"), lastFour("modrinth/Fabric"));
		assertEquals(List.of("a", "net.fabricmc.loader.impl.launch.knot.KnotClient", "--width", "854"), lastFour("Fabric"));
		assertEquals("-XstartOnFirstThread", GameCommand.of("java", List.of(), "a", List.of(), GameCommand.Place.MENU, true).get(1));
	}

	private static Process sleeper() throws IOException {
		return new ProcessBuilder(JAVA, "-cp", System.getProperty("java.class.path"), Sleeper.class.getName()).start();
	}

	/** Process id of something that is already gone. */
	private static long ended() throws Exception {
		Process process = new ProcessBuilder(JAVA, "-version").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
		process.waitFor();
		return process.pid();
	}

	private static List<String> fakeGame() {
		return List.of(JAVA, "-cp", System.getProperty("java.class.path"), FakeGame.class.getName(), "--accessToken", SECRET, "--name", "two words");
	}

	private static void end(Process helper) throws InterruptedException {
		assertTrue(helper.waitFor(30, TimeUnit.SECONDS), "the helper hangs");
		assertEquals(0, helper.exitValue());
	}

	private List<String> names() throws IOException {
		try (Stream<Path> files = Files.list(mods)) {
			return files.map(file -> file.getFileName().toString()).sorted().toList();
		}
	}

	private List<String> starts() throws IOException {
		return Files.readAllLines(game.resolve("starts.txt"));
	}

	static final class Sleeper {
		private Sleeper() {
		}

		public static void main(String[] args) throws InterruptedException {
			Thread.sleep(20_000);
		}
	}

	private static List<String> lastFour(String versionType) {
		List<String> command = GameCommand.of("java", List.of(), "a", List.of("--versionType", versionType, "--width", "854"), GameCommand.Place.MENU, false);
		return command.subList(command.size() - 4, command.size());
	}
}
