package dev.qdhshamiro.livemods.engine.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.change.Change.Kind;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.Hook;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;
import mini.game.Lantern;

/** A mod that takes something away from the game cannot go off while the game runs, or the game would miss it. */
class StuckModTest {
	private static final String A = "mod-a";
	private static final String S = "mod-s";

	/** This mod is a real jar in the folder for mods from the start on. */
	private final Path game = Path.of(System.getProperty("mini.stuckGame")).toAbsolutePath().normalize();
	private final Path jar = game.resolve("mods/mod-s.jar");
	private Stage stage;

	@BeforeEach
	void open() throws IOException {
		for (String file : List.of("state.json", "settings.json", "profiles.json")) Files.deleteIfExists(game.resolve("livemods").resolve(file));
		stage = new Stage(game);
		stage.desk.started();
		stage.desk.tick();
		assertEquals("electric", new Lantern().shine());
	}

	@AfterEach
	void everybodyOn() {
		Gates.set(A, true);
	}

	@Test
	void whatItTakesAwayIsFound() {
		assertTrue(HookRegistry.isStuck(S));
		assertFalse(HookRegistry.isStuck(A));
		Set<String> stuck = HookRegistry.of(S).stream().filter(hook -> hook.outcome() == Hook.Outcome.STUCK).map(hook -> hook.method().replaceAll(".*\\$|\\(.*", "")).collect(Collectors.toSet());
		assertEquals(Set.of("noSines", "noCosines", "noOil", "noWick"), stuck);
	}

	@Test
	void itGoesOffWithTheNextStart() {
		assertEquals(Desk.State.STUCK, state());
		stage.click(S);
		assertEquals("electric", new Lantern().shine(), "nothing may move");
		assertTrue(Gates.isOn(S));
		assertEquals(Desk.State.GOING, state());
		assertTrue(stage.shows(S + " goes off with a restart"));
		assertTrue(stage.desk.needsRestart());
		assertEquals(Set.of(jar), stage.changes.movesAtExit().keySet());
		assertTrue(stage.changes.turn(S, false).isEmpty(), "twice");

		stage.click(S);
		assertEquals(Desk.State.STUCK, state());
		assertFalse(stage.desk.needsRestart());
		assertTrue(stage.changes.movesAtExit().isEmpty());
	}

	@Test
	void undoTakesItBack() {
		stage.click(S);
		stage.click("Undo");
		assertEquals(Desk.State.STUCK, state());
		assertTrue(stage.changes.movesAtExit().isEmpty());
		assertTrue(stage.changes.last().isEmpty());
	}

	@Test
	void removedItRunsUntilTheEnd() {
		stage.changes.remove(S);
		stage.desk.open(true);
		assertEquals(Desk.State.REMOVED, state());
		assertTrue(stage.desk.needsRestart());
		assertTrue(Gates.isOn(S));
		stage.changes.undo();
		assertTrue(stage.changes.movesAtExit().isEmpty());
	}

	@Test
	void aProfileWaitsForIt() {
		var outcome = stage.changes.profile("pvp", List.of(), List.of(A, S)).orElseThrow();
		assertEquals(Set.of(A, S), Set.copyOf(outcome.change().off()));
		assertEquals(List.of(S), outcome.missing());
		assertFalse(Gates.isOn(A));
		assertTrue(Gates.isOn(S));
		assertFalse(stage.changes.isWanted(S));
		assertEquals(Set.of(jar), stage.changes.movesAtExit().keySet());

		outcome = stage.changes.profile("all", List.of(A, S), List.of()).orElseThrow();
		assertEquals(Kind.PROFILE, outcome.change().kind());
		assertEquals(Set.of(A, S), Set.copyOf(outcome.change().on()));
		assertTrue(outcome.missing().isEmpty());
		assertTrue(stage.changes.isWanted(S));
		assertTrue(stage.changes.movesAtExit().isEmpty());
	}

	@Test
	void withoutAJarOfItsOwnItStaysOn() throws IOException {
		Path elsewhere = Files.createDirectories(game.resolve("elsewhere"));
		Stage other = new Stage(elsewhere);
		assertTrue(other.changes.isFixed(S));
		assertTrue(other.changes.turn(S, false).isEmpty());
		assertTrue(other.changes.profile("pvp", List.of(), List.of(S)).isEmpty());
	}

	@Test
	void theQuickRestartLeavesItAlone() {
		SwitchBoard.openAll();
		assertTrue(SwitchBoard.set(S, false).moved().isEmpty());
		assertTrue(Gates.isOn(S));
	}

	private Desk.State state() {
		return stage.desk.mods().stream().filter(mod -> mod.item().id().equals(S)).findFirst().orElseThrow().state();
	}
}
