package dev.qdhshamiro.livemods.engine.gate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.qdhshamiro.livemods.engine.boot.LiveEngine;
import mini.game.Game;
import mini.game.Item;

/** Runs in the real class loader of Fabric with the real Mixin, on the mini game and the two mods next to this test. */
class GateTest {
	private static final String A = "mod-a";
	private static final String B = "mod-b";

	@BeforeAll
	static void engineRuns() {
		assertNull(LiveEngine.problem());
		new Game();
	}

	@AfterEach
	void allOn() {
		Gates.set(A, true);
		Gates.set(B, true);
	}

	static Stream<Arguments> hooks() {
		return Stream.of(
				hook("Inject, cancelled", game -> { game.tick(); return game.ticks; }, 0, 1),
				hook("ModifyArg with index", game -> game.greet("bob"), "hi BOB2", "hi bob"),
				hook("ModifyConstant on instanceof", game -> game.isText(1) + " " + game.isText("a"), "true true", "false true"),
				hook("ModifyArg with extra parameter", game -> game.whisper("bob", 7), "psst bob7", "psst bob"),
				hook("ModifyArgs", game -> game.move(1, 2), "101/102", "1/2"),
				hook("ModifyConstant", Game::reach, 5.0, 3.0),
				hook("ModifyVariable", game -> game.speed(5), 12, 10),
				hook("ModifyExpressionValue", Game::level, 401L, 41L),
				hook("ModifyReceiver", game -> game.look(new Item("mine")), "swapped", "mine"),
				hook("WrapWithCondition", game -> { game.chat("x"); return game.log; }, List.of(), List.of("x")),
				hook("WrapOperation with extra parameter", game -> game.wrappedCall("a", 1), "<a2falsea>", "a1true"),
				hook("WrapOperation on a field", Game::wrappedField, 1020, 20),
				hook("WrapMethod", game -> game.wrappedMethod(1, 2), -3L, 3L),
				hook("WrapMethod, static", game -> Game.wrappedStatic("s"), "[s]", "s"),
				hook("WrapMethod, void", game -> { game.wrappedVoid(); return game.ticks; }, 0, 10),
				hook("Redirect of a call", game -> game.redirectedCall("a", 1), "redirected", "a1false"),
				hook("Redirect of a static call", game -> game.redirectedStatic("x"), "redirected", "static x"),
				hook("Redirect of a super call", Game::redirectedSuper, "redirected", "body"),
				hook("Redirect of a field", Game::redirectedGet, -1, 20),
				hook("Redirect of a field write", game -> { game.redirectedPut(7); return game.health; }, -7, 7),
				hook("Redirect of a static field", Game::redirectedStaticGet, -1, 10),
				hook("Redirect of an array read", game -> game.redirectedArray(2), -1, 3),
				hook("Redirect of an array write", game -> { game.redirectedArraySet(0, 8); return game.slots[0]; }, -8, 8),
				hook("Redirect of an array length", Game::redirectedLength, -1, 3),
				hook("Redirect of new", game -> game.redirectedNew("n").describe(), "redirected", "n"),
				hook("Redirect of instanceof", game -> game.redirectedInstanceof(new Item("i")), false, true),
				hook("Redirect with extra parameter", game -> game.redirectedLocal("a", 3), "a3", "a3false"),
				hook("Redirect of two different calls", Game::redirectedTwice, "9:9", "1:2"),
				hook("Two redirects with the same name", game -> game.measure("abc"), 300, 4),
				hook("Overwrite", Game::title, "overwritten", "vanilla t!"),
				hook("Overwrite, static", game -> Game.sum(1, 2), -1, 3),
				hook("Override of a superclass method", Game::weight, 101, 1),
				hook("Override of an interface method", Game::label, "labelled", "none"),
				// the second mod is in the same place and has to stay
				// a cancelled method returns before mod-b, with or without LiveMods
				hook("Inject at return, next to mod-b", game -> game.damage(4), 8, 5),
				hook("ModifyReturnValue, next to mod-b", Game::armor, 16, 6),
				hook("Redirect inside a WrapOperation of mod-b", Game::sharedCall, "b(redirected)", "b(shared1true)"),
				hook("Overwrite inside a WrapMethod of mod-b", Game::wrappedOverwrite, "b(overwritten)", "b(vanilla)"));
	}

	private static Arguments hook(String name, Function<Game, Object> call, Object on, Object off) {
		return Arguments.of(name, call, on, off);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("hooks")
	void switchesOffAndOnAgain(String name, Function<Game, Object> call, Object on, Object off) {
		Supplier<Object> run = () -> call.apply(new Game());
		for (int round = 0; round < 20; round++) {
			Gates.set(A, true);
			assertEquals(on, run.get(), "on, round " + round);
			Gates.set(A, false);
			long before = HookRegistry.runs(A);
			assertEquals(off, run.get(), "off, round " + round);
			assertEquals(before, HookRegistry.runs(A), "mod code ran while it was off");
		}
	}

	@Test
	void everyHookIsKnown() {
		assertEquals(List.of(), HookRegistry.open(A));
		assertEquals(List.of(), HookRegistry.open(B));
		assertTrue(HookRegistry.of(A).size() >= 33, () -> HookRegistry.of(A).toString());
	}

	@Test
	void constructorHookKeepsPreparingFields() {
		Gates.set(A, false);
		Game game = new Game();
		Gates.set(A, true);
		assertEquals("ready", ((mod.a.Tagged) (Object) game).modATag());
		Hook hook = only(A, "prepare");
		assertEquals(Hook.Outcome.KEPT, hook.outcome());
	}

	@Test
	void constructorHookOfAFailedModStops() {
		Gates.set(A, false);
		Gates.fail(A);
		assertNull(((mod.a.Tagged) (Object) new Game()).modATag());
		Gates.set(A, true);
		assertEquals("ready", ((mod.a.Tagged) (Object) new Game()).modATag());
	}

	@Test
	void overwriteSaysWhoElsePauses() {
		Hook hook = only(A, "busy()");
		assertEquals(Hook.Outcome.PARTIAL, hook.outcome());
		assertTrue(hook.note().contains(B), hook.note());
		assertEquals("overwritten busy b", new Game().busy());
		Gates.set(A, false);
		assertEquals("vanilla busy", new Game().busy());
	}

	@Test
	void secondModSwitchesAlone() {
		Gates.set(B, false);
		assertEquals("redirected", new Game().sharedCall());
		assertEquals(15, new Game().armor());
		Gates.set(A, false);
		assertEquals("shared1true", new Game().sharedCall());
		assertEquals(5, new Game().armor());
	}

	@Test
	void anotherThreadSeesTheSwitch() throws InterruptedException {
		Game game = new Game();
		Thread loop = new Thread(() -> {
			while (game.armor() == 16) Thread.onSpinWait();
		});
		loop.start();
		Thread.sleep(200);
		Gates.set(A, false);
		loop.join(5000);
		assertTrue(!loop.isAlive(), "the loop never noticed");
	}

	@Test
	void redirectWithoutATargetIsNoHook() {
		assertTrue(HookRegistry.of(A).stream().noneMatch(hook -> hook.method().contains("$never")));
	}

	@Test
	void hookSaysWhereItIs() {
		assertEquals(List.of("busy()Ljava/lang/String;"), only(A, "busy()").into());
		assertEquals(List.of("damage(I)I"), only(A, "$doubleDamage").into());
		assertEquals(List.of("redirectedStatic(Ljava/lang/String;)Ljava/lang/String;"), only(A, "$callStatic").into());
		assertEquals(List.of("wrappedField()I"), only(A, "$wrapField").into());
	}

	private static Hook only(String modId, String method) {
		List<Hook> hooks = HookRegistry.of(modId).stream().filter(hook -> hook.method().contains(method)).toList();
		assertEquals(1, hooks.size(), hooks::toString);
		assertNotNull(hooks.get(0).target());
		return hooks.get(0);
	}
}
