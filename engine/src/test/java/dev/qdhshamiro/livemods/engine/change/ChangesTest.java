package dev.qdhshamiro.livemods.engine.change;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import dev.qdhshamiro.livemods.engine.change.Change.Kind;
import dev.qdhshamiro.livemods.engine.change.Changes.Outcome;
import dev.qdhshamiro.livemods.engine.gate.Gates;

class ChangesTest {
	private static final String A = "mod-a";
	private static final String B = "mod-b";
	private static final String GONE = "not-loaded";
	private static final String NEW = "new-mod";

	/** Nobody can delete the copy of a mod that has joined. */
	@TempDir(cleanup = CleanupMode.NEVER)
	Path temp;
	private Path game;
	private Path jar;
	private Changes changes;

	@BeforeEach
	void folders() throws IOException {
		game = temp.toAbsolutePath().normalize();
		jar = Files.createDirectories(game.resolve("mods")).resolve("a.jar");
		Files.writeString(jar, "a");
		changes = new Changes(game);
	}

	@AfterEach
	void everybodyOn() {
		Gates.set(A, true);
		Gates.set(B, true);
	}

	@Test
	void offStaysOffAfterARestart() {
		assertEquals(Kind.OFF, changes.turn(A, false).orElseThrow().change().kind());
		assertTrue(changes.turn(A, false).isEmpty(), "was off already");

		restart(false);
		assertFalse(Gates.isOn(A));
		changes.turn(A, true);
		restart(false);
		assertTrue(Gates.isOn(A));
	}

	@Test
	void whatWentWithItComesBackWithIt() throws IOException {
		aTookB();
		assertEquals(List.of(A, B), changes.turn(A, true).orElseThrow().change().on());
		assertTrue(Gates.isOn(B));
		changes.undo();
		assertFalse(Gates.isOn(A) || Gates.isOn(B));
	}

	@Test
	void whatThePlayerTurnedOffStaysOff() throws IOException {
		aTookB();
		changes.turn(B, true);
		changes.turn(B, false);
		assertEquals(List.of(A), changes.turn(A, true).orElseThrow().change().on());
		assertFalse(Gates.isOn(B));
	}

	@Test
	void aRemovedModStaysAway() throws IOException {
		aTookB();
		changes.remove(B, jar);
		assertEquals(List.of(A), changes.turn(A, true).orElseThrow().change().on());
		assertFalse(Gates.isOn(B));
		assertTrue(changes.isLeaving(jar));
		changes.undo();
		changes.undo();
		assertEquals(List.of(A, B), changes.turn(A, true).orElseThrow().change().on(), "nobody has removed it any more");
	}

	@Test
	void whatAProfileWantsOffStaysOff() throws IOException {
		aTookB();
		changes.profile("pvp", List.of(), List.of(B));
		restart(false);
		assertEquals(List.of(A), changes.turn(A, true).orElseThrow().change().on());
		changes.turn(B, true);
		aTookB();
		assertEquals(List.of(A, B), changes.turn(A, true).orElseThrow().change().on(), "the player had it on since then");
	}

	/** As if mod B needed mod A. */
	private void aTookB() throws IOException {
		new Journal(game).add(new Change(Kind.OFF, A, List.of(), List.of(A, B), List.of()));
		restart(false);
		assertFalse(Gates.isOn(A) || Gates.isOn(B));
	}

	@Test
	void undoGoesBackStepByStep() {
		changes.turn(A, false);
		changes.turn(A, true);
		changes.undo();
		assertFalse(Gates.isOn(A));
		restart(false);
		assertEquals(Kind.OFF, changes.last().orElseThrow().kind());
		changes.undo();
		assertTrue(Gates.isOn(A));
		assertTrue(changes.undo().isEmpty());
	}

	@Test
	void removedJarMovesWhenTheGameEnds() throws IOException {
		changes.remove(A, jar);
		assertFalse(Gates.isOn(A));
		assertTrue(Files.exists(jar));
		assertEquals(Map.of(jar, removed("a.jar")), changes.movesAtExit());
		assertTrue(changes.remove(A, jar).isEmpty(), "twice");
	}

	@Test
	void undoBeforeTheEndLeavesTheJarAlone() {
		changes.remove(A, jar);
		changes.undo();
		assertTrue(Gates.isOn(A));
		assertEquals(Map.of(), changes.movesAtExit());
	}

	@Test
	void undoAfterTheEndBringsTheJarBack() throws IOException {
		changes.remove(A, jar);
		end();
		assertEquals(Map.of(), changes.movesAtExit());
		changes.undo();
		assertEquals(Map.of(removed("a.jar"), jar), changes.movesAtExit());
	}

	@Test
	void undoSaysWhichModsNeedARestart() throws IOException {
		changes.remove(GONE, jar);
		new Journal(game).add(new Change(Kind.REMOVE, GONE, List.of(), List.of(GONE), List.of()));
		changes = new Changes(game);
		assertEquals(List.of(GONE), changes.undo().orElseThrow().missing());
	}

	@Test
	void aCrashTakesTheMovesBack() {
		changes.turn(A, false);
		changes.remove(A, jar);
		restart(true);
		assertEquals(Map.of(), changes.movesAtExit());
		assertEquals(Kind.OFF, changes.last().orElseThrow().kind(), "the crashed step is gone, the one before is not");
	}

	@Test
	void movesThatNeverHappenedStay() {
		changes.remove(A, jar);
		restart(false);
		assertEquals(1, changes.movesAtExit().size());
		assertFalse(Gates.isOn(A));
	}

	@Test
	void removingTheSameNameTwiceKeepsBoth() throws IOException {
		changes.remove(A, jar);
		end();
		Files.writeString(jar, "newer");
		changes.remove(A, jar);
		assertEquals(Map.of(jar, removed("2-a.jar")), changes.movesAtExit());
	}

	@Test
	void aBrokenFileIsKeptAndDoesNotStopTheGame() throws IOException {
		for (String broken : List.of("{ not json", "{\"off\":null}", "{\"history\":[{}]}", "")) {
			Path state = Files.createDirectories(game.resolve("livemods")).resolve("state.json");
			Files.writeString(state, broken);
			changes = new Changes(game);
			assertTrue(changes.last().isEmpty());
			assertEquals(broken, Files.readString(state.resolveSibling("state.broken.json")));
			assertTrue(changes.turn(A, false).orElseThrow().problems().isEmpty());
			Gates.set(A, true);
		}
	}

	@Test
	void theHistoryHasAnEnd() {
		for (int i = 0; i < Journal.STEPS + 6; i++) changes.turn(A, i % 2 == 1);
		int steps = 0;
		while (changes.undo().isPresent()) steps++;
		assertEquals(Journal.STEPS, steps);
	}

	@Test
	void aProfileIsOneStep() {
		assertEquals(List.of(A), changes.profile("pvp", List.of(), List.of(A)).orElseThrow().change().off());
		assertFalse(Gates.isOn(A));
		assertTrue(changes.profile("pvp", List.of(), List.of(A)).isEmpty(), "nothing to do");
		assertEquals(List.of(A), changes.profile("all", List.of(A, GONE), List.of()).orElseThrow().change().on());
		assertTrue(Gates.isOn(A));
		changes.undo();
		assertFalse(Gates.isOn(A));
	}

	/** One test, because a mod cannot join the same game twice. */
	@Test
	void anAddedModCanGoAndComeBack() throws Exception {
		Path added = jar.resolveSibling("new.jar");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(added))) {
			out.putNextEntry(new ZipEntry("fabric.mod.json"));
			out.write("{\"schemaVersion\": 1, \"id\": \"new-mod\", \"version\": \"1.0.0\", \"depends\": {\"mod-a\": \"*\"}}".getBytes(StandardCharsets.UTF_8));
		}
		changes.turn(A, false);
		Outcome outcome = changes.add(changes.look(List.of(added)), List.of());
		assertEquals(List.of(), outcome.problems());
		assertEquals(new Change(Kind.ADD, NEW, List.of(NEW, A), List.of(), List.of(new Move("livemods/removed/new.jar", "mods/new.jar"))), outcome.change());
		assertTrue(Gates.isOn(NEW) && Gates.isOn(A));
		assertEquals(Map.of(), changes.movesAtExit(), "it is there already");
		assertEquals(added, changes.jarOf(NEW).orElseThrow());

		changes.undo();
		assertFalse(Gates.isOn(NEW) || Gates.isOn(A));
		assertEquals(Map.of(added, removed("new.jar")), changes.movesAtExit());
		changes.turn(NEW, true);
		assertTrue(Gates.isOn(NEW) && Gates.isOn(A));
		assertEquals(Map.of(), changes.movesAtExit(), "it stays");

		changes.keepOut(NEW);
		assertEquals(Map.of(), changes.movesAtExit(), "it is on");
		changes.turn(NEW, false);
		for (int i = 0; i < 2; i++) changes.keepOut(NEW);
		assertEquals(Map.of(added, added.resolveSibling("new.jar.disabled")), changes.movesAtExit());
		changes.undo();
		assertTrue(Gates.isOn(NEW));
		assertEquals(Map.of(), changes.movesAtExit());

		Path fresh = Files.createDirectories(game.resolve("livemods/downloads")).resolve("new-2.jar");
		Files.copy(added, fresh);
		changes.update(NEW, List.of(fresh)).orElseThrow();
		Map<Path, Path> update = Map.of(added, removed("new.jar"), fresh, added.resolveSibling("new-2.jar"));
		assertEquals(update, changes.movesAtExit());
		changes.turn(NEW, false);
		changes.turn(NEW, true);
		assertEquals(update, changes.movesAtExit(), "never two versions of it");
		for (int i = 0; i < 3; i++) changes.undo();
		assertEquals(Map.of(), changes.movesAtExit());

		changes.undo();
		assertEquals(Map.of(added, removed("new.jar")), changes.movesAtExit());
		end();
		assertTrue(Files.exists(removed("new.jar")));
		assertThrows(IllegalArgumentException.class, () -> changes.look(List.of(removed("new.jar"))));
	}

	@Test
	void modsElsewhereHaveNoJar() {
		assertTrue(changes.jarOf(A).isEmpty());
		assertTrue(changes.jarOf("java").isEmpty());
		assertTrue(changes.remove(A).isEmpty());
		assertTrue(Gates.isOn(A));
	}

	private Path removed(String name) {
		return game.resolve("livemods/removed").resolve(name);
	}

	/** Does what the helper does, then starts again. */
	private void end() throws IOException {
		for (Map.Entry<Path, Path> move : changes.movesAtExit().entrySet()) {
			Files.createDirectories(move.getValue().getParent());
			Files.move(move.getKey(), move.getValue());
		}
		restart(false);
	}

	private void restart(boolean crashed) {
		Gates.set(A, true);
		Gates.set(B, true);
		changes = new Changes(game);
		assertEquals(List.of(), changes.started(crashed));
	}
}
