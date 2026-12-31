package dev.qdhshamiro.livemods.engine.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.stream.Stream;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.fabricmc.fabric.impl.base.event.EventFactoryImpl;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.ThrowingSupplier;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.board.SwitchResult;
import dev.qdhshamiro.livemods.engine.boot.LiveEngine;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import mini.game.Game;
import mini.game.Listener;
import mod.a.ModA;
import mod.b.ModB;

/** With the real event code of Fabric API. */
class EventSwitchTest {
	private static final String A = "mod-a";
	private static final String B = "mod-b";

	/** The two ways to make an event. The second one exists since Minecraft 26.4 and generates its invokers in the background. */
	enum Style {
		PLAIN, GENERATED;

		boolean exists() {
			return this == PLAIN || Arrays.stream(EventFactory.class.getClasses()).anyMatch(type -> type.getSimpleName().equals("Behavior"));
		}

		@SuppressWarnings({"unchecked", "rawtypes"})
		Event<Listener> create() {
			if (this == PLAIN) {
				return EventFactory.createArrayBacked(Listener.class, listeners -> log -> {
					for (Listener listener : listeners) listener.hear(log);
				});
			}
			return reflect(() -> {
				Class behavior = Class.forName("net.fabricmc.fabric.api.event.EventFactory$Behavior");
				Method create = EventFactory.class.getMethod("create", Class.class, behavior);
				return (Event<Listener>) create.invoke(null, Listener.class, Enum.valueOf(behavior, "INVOKE_ALL"));
			});
		}
	}

	@BeforeAll
	static void engineRuns() {
		assertNull(LiveEngine.problem());
	}

	@AfterEach
	void allOn() {
		set(A, true);
		set(B, true);
	}

	@ParameterizedTest
	@EnumSource
	void listenersComeBackInOrder(Style style) {
		if (!style.exists()) return;
		Event<Listener> event = style.create();
		event.register(ModA.listener("a1"));
		event.register(ModB.listener("b1"));
		event.register(ModA.listener("a2"));
		event.register(ModB.listener("b2"));
		for (int round = 0; round < 20; round++) {
			assertEquals(List.of("a1", "b1", "a2", "b2"), settled(event));
			set(A, false);
			assertEquals(List.of("b1", "b2"), settled(event));
			set(B, false);
			assertEquals(List.of(), settled(event));
			set(A, true);
			assertEquals(List.of("a1", "a2"), settled(event));
			set(B, true);
		}
	}

	/** Some mods start with an event of their own. Nobody else has to hear from them yet. */
	@ParameterizedTest
	@EnumSource
	void newModsHearTheirOwnEventsAtTheirStart(Style style) {
		if (!style.exists()) return;
		Event<Listener> old = style.create();
		set(A, false);
		Gates.starting(List.of(A));
		Event<Listener> own;
		try {
			own = style.create();
			own.register(ModA.listener("a"));
			old.register(ModA.listener("a"));
			assertEquals(List.of("a"), heard(own));
			assertEquals(List.of(), heard(old));
		} finally {
			Gates.started();
		}
		set(A, true);
		assertEquals(List.of("a"), heard(own));
		assertEquals(List.of("a"), heard(old));
		set(A, false);
		assertEquals(List.of(), heard(own));
	}

	/** The invoker is a constant for the JIT compiler since Minecraft 26.4, so an old one must never answer. */
	@ParameterizedTest
	@EnumSource
	void firesRightAfterTheSwitch(Style style) {
		if (!style.exists()) return;
		Event<Listener> event = style.create();
		for (int i = 0; i < 6; i++) event.register(i % 2 == 0 ? ModA.listener("a") : ModB.listener("b"));
		for (int round = 0; round < 300; round++) {
			set(A, false);
			assertEquals(List.of("b", "b", "b"), heard(event));
			set(A, true);
			assertEquals(List.of("a", "b", "a", "b", "a", "b"), heard(event));
		}
	}

	@ParameterizedTest
	@EnumSource
	void oldInvokerFromTheBackgroundStaysOut(Style style) {
		if (style == Style.PLAIN || !style.exists()) return;
		Event<Listener> event = style.create();
		Runnable release = reflect(() -> (Runnable) EventFactoryImpl.class.getMethod("blockInvokerGeneration").invoke(null));
		event.register(ModA.listener("a"));
		event.register(ModB.listener("b"));
		set(A, false);
		release.run();
		assertEquals(List.of("b"), settled(event));
		set(A, true);
		assertEquals(List.of("a", "b"), settled(event));
	}

	@ParameterizedTest
	@EnumSource
	void listenerRegisteredWhileOffWaits(Style style) {
		if (!style.exists()) return;
		Event<Listener> event = style.create();
		set(A, false);
		event.register(ModA.listener("a"));
		event.register(ModB.listener("b"));
		assertEquals(List.of("b"), settled(event));
		set(A, true);
		assertEquals(List.of("a", "b"), settled(event));
	}

	@Test
	void phasesKeepTheirOrder() {
		Event<Listener> event = Style.PLAIN.create();
		register(event, "late", ModA.listener("late a"));
		register(event, "early", ModB.listener("early b"));
		register(event, "early", ModA.listener("early a"));
		event.register(ModB.listener("b"));
		order(event, "early", "late");
		List<String> all = heard(event);
		assertTrue(all.indexOf("early b") < all.indexOf("late a"), all::toString);
		set(A, false);
		assertEquals(all.stream().filter(name -> name.endsWith("b")).toList(), heard(event));
		set(A, true);
		assertEquals(all, heard(event));
	}

	@Test
	void listenerFromMixinBelongsToItsMod() {
		Event<Listener> event = Style.PLAIN.create();
		new Game().listen(event::register);
		event.register(log -> log.add("nobody"));
		assertEquals(List.of("mixin a", "nobody"), heard(event));
		set(A, false);
		assertEquals(List.of("nobody"), heard(event));
	}

	@Test
	void otherEventsAreLeftAlone() {
		Event<Listener> onlyB = Style.PLAIN.create();
		onlyB.register(ModB.listener("b"));
		Listener before = onlyB.invoker();
		set(A, false);
		assertSame(before, onlyB.invoker());
	}

	@Test
	void onlyTheListenersOfOneMod() {
		Event<Listener> event = Style.PLAIN.create();
		event.register(ModA.listener("a"));
		event.register(ModB.listener("b"));
		BitSet gates = new BitSet();
		gates.set(Gates.gateOf(B));
		SwitchableEvent switchable = (SwitchableEvent) (Object) event;
		List<String> log = new ArrayList<>();
		((Listener) switchable.livemods$only(gates)).hear(log);
		assertEquals(List.of("b"), log);
		assertTrue(switchable.livemods$concerns(gates));
	}

	private static void set(String mod, boolean on) {
		SwitchResult result = SwitchBoard.set(mod, on);
		assertEquals(List.of(), result.problems());
		assertEquals(on, Gates.isOn(mod));
	}

	private static List<String> heard(Event<Listener> event) {
		List<String> log = new ArrayList<>();
		event.invoker().hear(log);
		return log;
	}

	/** Also waits for the invoker from the background, which must not change anything. */
	private static List<String> settled(Event<Listener> event) {
		List<String> before = heard(event);
		Stream.of(EventFactoryImpl.class.getMethods()).filter(method -> method.getName().equals("awaitInvokerGeneration"))
				.forEach(method -> reflect(() -> method.invoke(null)));
		assertEquals(before, heard(event));
		return before;
	}

	/** Another class in each Minecraft line, so the field cannot be named directly. */
	private static Class<?> phaseType() {
		return reflect(() -> Event.class.getField("DEFAULT_PHASE").getType());
	}

	private static Object phase(String name) {
		return reflect(() -> phaseType().getConstructor(String.class, String.class).newInstance("mini", name));
	}

	private static void register(Event<Listener> event, String phase, Listener listener) {
		reflect(() -> Event.class.getMethod("register", phaseType(), Object.class).invoke(event, phase(phase), listener));
	}

	private static void order(Event<Listener> event, String first, String second) {
		Class<?> type = phaseType();
		reflect(() -> Event.class.getMethod("addPhaseOrdering", type, type).invoke(event, phase(first), phase(second)));
	}

	private static <T> T reflect(ThrowingSupplier<T> call) {
		try {
			return call.get();
		} catch (Throwable e) {
			throw new AssertionError(e);
		}
	}
}
