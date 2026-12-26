package dev.qdhshamiro.livemods.engine.board;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import mini.game.Game;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.Hook;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;

/** The game has errors right after mods have changed, long after that and without any reason. */
class SafetyNetTest {
	private static final String MOD = "mod-a";
	private final List<String> told = new ArrayList<>();
	private long now;

	@BeforeEach
	void longAfterTheLastTest() {
		now = SafetyNet.clock.getAsLong() + TimeUnit.HOURS.toNanos(1);
		SafetyNet.clock = () -> now;
		SafetyNet.tell(told::add);
		Gates.set(MOD, true);
	}

	@AfterEach
	void allOn() {
		Gates.set(MOD, true);
		Gates.set("mod-b", true);
	}

	private void wait(int seconds) {
		now += TimeUnit.SECONDS.toNanos(seconds);
	}

	private static Throwable at(String type, String method) {
		Throwable error = new IllegalStateException("broken");
		error.setStackTrace(new StackTraceElement[] {new StackTraceElement("java.util.List", "of", null, -1), new StackTraceElement(type, method, null, -1)});
		return error;
	}

	private static void offAndOn() {
		SwitchBoard.set(MOD, false);
		assertEquals(1, SwitchBoard.set(MOD, true).moved().size());
	}

	@Test
	void anErrorRightAfterAModWentOnTurnsItOff() {
		offAndOn();
		assertTrue(SafetyNet.holds(at("some.Game", "tick")));
		assertFalse(Gates.isOn(MOD));
		assertTrue(told.get(0).contains("went off again"), told::toString);
	}

	@Test
	void anErrorRightAfterAModWentOffTurnsItOn() {
		SwitchBoard.set(MOD, false);
		assertTrue(SafetyNet.holds(at("some.Game", "tick")));
		assertTrue(Gates.isOn(MOD));
	}

	@Test
	void otherThreadsMayStumbleOverItForAMoment() {
		offAndOn();
		assertTrue(SafetyNet.holds(at("some.Game", "tick")));
		wait(1);
		assertTrue(SafetyNet.holds(at("some.Game", "tick")));
		assertEquals(1, told.size());
		wait(10);
		assertFalse(SafetyNet.holds(at("some.Game", "tick")), "the same error once more has another reason");
	}

	@Test
	void whatIsLeftOfAnErrorDoesNotHitTheNextMod() {
		offAndOn();
		wait(20);
		SwitchBoard.set("mod-b", false);
		SwitchBoard.set("mod-b", true);
		assertTrue(SafetyNet.holds(at("some.Game", "tick")));
		assertTrue(SafetyNet.holds(at("some.Game", "tick")));
		assertFalse(Gates.isOn("mod-b"));
		assertTrue(Gates.isOn(MOD), "it changed long before the other one");
		assertTrue(SafetyNet.holds(at("mod.a.ModA", "onInitialize")));
		assertFalse(Gates.isOn(MOD), "this one is its own");
	}

	@Test
	void anotherThreadKnowsAtOnceWhetherItCanGoOn() {
		assertFalse(SafetyNet.canHold(at("some.Game", "tick")));
		offAndOn();
		assertTrue(SafetyNet.canHold(at("some.Game", "tick")));
		assertTrue(Gates.isOn(MOD), "only the main thread turns something off");
		assertTrue(SafetyNet.holds(at("some.Game", "tick")));
		assertTrue(SafetyNet.canHold(at("some.Game", "tick")), "it may still be in the middle of it");
		wait(10);
		assertFalse(SafetyNet.canHold(at("some.Game", "tick")));
	}

	@Test
	void anErrorOfItsOwnAlsoCountsLater() {
		offAndOn();
		wait(600);
		assertFalse(SafetyNet.holds(at("some.Game", "tick")));
		assertTrue(Gates.isOn(MOD));
		assertTrue(SafetyNet.holds(new RuntimeException(at("mod.a.ModA", "onInitialize"))), "the first reason is inside");
		assertFalse(Gates.isOn(MOD));
	}

	@Test
	void anErrorInAMethodItChangesAlsoCountsLater() {
		new Game();
		Hook hook = HookRegistry.of(MOD).stream().filter(each -> each.outcome() == Hook.Outcome.GATED).findFirst().orElseThrow();
		offAndOn();
		wait(600);
		assertTrue(SafetyNet.holds(at(hook.target(), hook.method().substring(0, hook.method().indexOf('(')))));
		assertFalse(Gates.isOn(MOD));
	}

	@Test
	void whatNobodyHasChangedIsLeftAlone() {
		assertFalse(SafetyNet.holds(at("mod.a.ModA", "onInitialize")));
		assertTrue(Gates.isOn(MOD));
		assertTrue(told.isEmpty());
	}

	/** The game itself fails, only the message says whose class it was. */
	@Test
	void theMessageCanNameTheMod() {
		offAndOn();
		wait(600);
		Throwable error = new ClassCastException("class some.Game cannot be cast to class mod.a.ModA (both are in the unnamed module of loader 'knot')");
		error.setStackTrace(at("some.Game", "tick").getStackTrace());
		assertTrue(SafetyNet.holds(error));
		assertFalse(Gates.isOn(MOD));
	}

	/** Writing on the screen can run into the same error. */
	@Test
	void goesOnWhenThePlayerCannotBeTold() {
		SafetyNet.tell(text -> {
			throw new IllegalStateException("broken");
		});
		offAndOn();
		assertTrue(SafetyNet.holds(at("some.Game", "tick")));
		assertFalse(Gates.isOn(MOD));
	}
}
