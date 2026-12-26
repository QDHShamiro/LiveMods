package dev.qdhshamiro.livemods.engine.restart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import dev.qdhshamiro.livemods.engine.restart.GameCommand.Place;

class RescueTest {
	private static final String JAVA = ProcessHandle.current().info().command().orElseThrow();
	private static final String SECRET = "secret-login-token";

	/** Deleted by {@link #end}. */
	@TempDir(cleanup = CleanupMode.NEVER)
	Path game;
	private Path mods;

	@BeforeEach
	void mods() throws IOException {
		mods = Files.createDirectories(game.resolve("mods"));
		jar("new.jar", "new");
		jar("need.jar", "need");
	}

	/** Their folder can only be deleted when they have ended, the helper too. */
	@AfterEach
	void end() throws Exception {
		for (String file : List.of("restarted.pid", "second.pid")) {
			Path pid = game.resolve(file);
			if (!Files.exists(pid)) continue;
			ProcessHandle.of(Long.parseLong(Files.readString(pid))).ifPresent(process -> {
				process.destroyForcibly();
				process.onExit().join();
			});
		}
		delete();
	}

	/** The helper takes a moment to end, and as long as it runs, Windows keeps its files. */
	private void delete() throws IOException, InterruptedException {
		for (int i = 0; i < 100; i++) {
			try {
				for (Path file : files(game).stream().sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
				return;
			} catch (IOException e) {
				Thread.sleep(100);
			}
		}
		throw new AssertionError("A process of the test still runs in " + game);
	}

	@Test
	void aCrashBringsTheGameBackWithoutTheNewJars() throws Exception {
		assertEquals(1, play("crash"));
		restarted();
		assertEquals(List.of("need.jar.disabled", "new.jar.disabled"), jars());
		assertEquals(List.of("--accessToken", SECRET, "--quickPlayMultiplayer", "example.org"), Files.readAllLines(game.resolve("restarted.txt")));
		Rescue.Note note = Rescue.take(game).orElseThrow();
		assertFalse(note.frozen());
		assertEquals("New Mod crashed the game, so it is off again.", note.message());
		assertEquals(Rescue.hash(mods.resolve("new.jar.disabled")), note.mods().get(0).hash());
		for (Path file : files(game.resolve("livemods"))) {
			if (Files.isRegularFile(file) && !file.toString().endsWith(".class")) assertFalse(Files.readString(file).contains(SECRET), file.toString());
		}
	}

	/** A crash closes the world too, and the game shows some more frames while it is saved. */
	@Test
	void comesBackToAWorldThatClosesDuringTheCrash() throws Exception {
		assertEquals(1, play("closing"));
		restarted();
		assertEquals(List.of("--accessToken", SECRET, "--quickPlayMultiplayer", "example.org"), Files.readAllLines(game.resolve("restarted.txt")));
	}

	@Test
	void aFrozenGameIsEnded() throws Exception {
		assertTrue(play("freeze") != 0);
		restarted();
		assertEquals(List.of("need.jar.disabled", "new.jar.disabled"), jars());
		assertTrue(Rescue.take(game).orElseThrow().frozen());
	}

	@Test
	void aSecondGameDoesNotTakeOver() throws Exception {
		play("second");
		restarted();
		ProcessHandle second = ProcessHandle.of(Long.parseLong(Files.readString(game.resolve("second.pid")))).orElse(null);
		if (second != null) second.onExit().get(10, TimeUnit.SECONDS);
	}

	@Test
	void closingTheGameChangesNothing() throws Exception {
		assertEquals(0, play("close"));
		nothingHappens();
	}

	@Test
	void aCrashAfterTheTimeChangesNothing() throws Exception {
		assertEquals(1, play("late"));
		nothingHappens();
	}

	@Test
	void aLoadingScreenMayStandStillForLonger() throws Exception {
		assertEquals(0, play("loading"));
		nothingHappens();
	}

	@Test
	void whatDidNotJoinStays() throws Exception {
		assertEquals(1, play("release"));
		ended();
		assertEquals(List.of("need.jar", "new.jar"), jars());
		assertFalse(Files.exists(game.resolve("restarted.txt")));
	}

	private int play(String how) throws Exception {
		Process played = new ProcessBuilder(JAVA, "-cp", System.getProperty("java.class.path"), Played.class.getName(), how).directory(game.toFile()).inheritIO().start();
		assertTrue(played.waitFor(60, TimeUnit.SECONDS), "did not end");
		return played.exitValue();
	}

	private void restarted() throws Exception {
		await(game.resolve("restarted.txt"), "");
	}

	private void ended() throws Exception {
		await(game.resolve("livemods/rescue.log"), "nothing to do");
	}

	private void nothingHappens() throws Exception {
		ended();
		assertEquals(List.of("need.jar", "new.jar"), jars());
		assertFalse(Files.exists(game.resolve("restarted.txt")));
		assertTrue(Rescue.take(game).isEmpty());
	}

	private static void await(Path file, String text) throws Exception {
		for (int i = 0; i < 300; i++) {
			if (Files.exists(file) && Files.readString(file).contains(text)) return;
			Thread.sleep(100);
		}
		Path log = file.resolveSibling("rescue.log");
		throw new AssertionError("Nothing in " + file + (Files.exists(log) ? ": " + Files.readString(log) : ""));
	}

	private static List<Path> files(Path folder) throws IOException {
		try (Stream<Path> files = Files.walk(folder)) {
			return files.toList();
		}
	}

	private List<String> jars() throws IOException {
		try (Stream<Path> files = Files.list(mods)) {
			return files.map(file -> file.getFileName().toString()).sorted().toList();
		}
	}

	private void jar(String name, String id) throws IOException {
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(mods.resolve(name)))) {
			out.putNextEntry(new ZipEntry("fabric.mod.json"));
			out.write(("{\"schemaVersion\": 1, \"id\": \"" + id + "\", \"version\": \"1\", \"name\": \"New Mod\"}").getBytes());
		}
	}

	/** The game a mod joins, and then something happens. */
	static final class Played {
		private static boolean isLoading;
		private static Place place = Place.server("example.org");

		private Played() {
		}

		public static void main(String[] args) throws Exception {
			String how = args[0];
			List<String> command = List.of(JAVA, "-cp", System.getProperty("java.class.path"), Restarted.class.getName(), "--accessToken", SECRET);
			Rescue rescue = new Rescue(Path.of(""), () -> command, () -> place, () -> isLoading,
					List.of("-Dlivemods.rescue.hangSeconds=3", "-Dlivemods.rescue.loadingSeconds=20"), how.equals("late") ? 2 : 60);
			rescue.prepare(List.of(Path.of("mods/new.jar"), Path.of("mods/need.jar")));
			rescue.watch();
			switch (how) {
				case "freeze" -> Thread.sleep(60_000);
				case "close" -> {
					rescue.closed();
					return;
				}
				case "late" -> run(rescue, 3500);
				case "closing" -> {
					place = null;
					run(rescue, 1500);
				}
				case "loading" -> {
					isLoading = true;
					rescue.beat();
					Thread.sleep(5000);
					isLoading = false;
					run(rescue, 1500);
					rescue.closed();
					return;
				}
				case "release" -> rescue.release();
				case "second" -> {
					Process second = new ProcessBuilder(JAVA, "-cp", System.getProperty("java.class.path"), QuickRestartTest.Sleeper.class.getName()).start();
					Files.writeString(Path.of("second.pid"), String.valueOf(second.pid()));
					rescue.second(second.pid());
				}
				default -> run(rescue, 1500);
			}
			Runtime.getRuntime().halt(1);
		}

		private static void run(Rescue rescue, int millis) throws InterruptedException {
			for (long end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis); System.nanoTime() < end; Thread.sleep(50)) rescue.beat();
		}
	}

	static final class Restarted {
		private Restarted() {
		}

		public static void main(String[] args) throws Exception {
			Files.writeString(Path.of("restarted.pid"), String.valueOf(ProcessHandle.current().pid()));
			Files.write(Path.of("restarted.tmp"), List.of(args));
			Files.move(Path.of("restarted.tmp"), Path.of("restarted.txt"));
		}
	}
}
